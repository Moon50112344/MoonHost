package com.example.core.ssh

import com.example.core.common.MoonHostError
import com.example.core.common.MoonHostErrorCode
import com.example.core.common.Validators
import com.example.core.data.LocalPreferencesStore
import com.example.core.data.SshAuthMethod
import com.example.core.data.TermuxConnectionProfile
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.security.Security
import java.util.Properties
import java.util.Vector

data class HardwareMetrics(
    val totalRamMb: Long = 0L,
    val availableRamMb: Long = 0L,
    val totalDiskMb: Long = 0L,
    val usedDiskMb: Long = 0L,
    val availableDiskMb: Long = 0L,
    val cpuCores: Int = 0,
    val loadAverage: String = "N/A",
    val architecture: String = "unknown",
    val javaVersion: String = "Not installed",
    val hasTmux: Boolean = false,
    val hasFlock: Boolean = false,
    val hasMoonHostDir: Boolean = false,
    val missingSubdirs: List<String> = emptyList()
) {
    val recommendedRamMb: Long
        get() = ((availableRamMb * 0.65).toLong().coerceIn(512L, 8192L) / 256L) * 256L
}

data class ReconciledServerState(
    val serverId: String,
    val isRunning: Boolean,
    val saveOffRecovered: Boolean,
    val hasInterruptedRestore: Boolean
)

data class RemoteFileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedEpochSec: Long
)

sealed interface SshResult<out T> {
    data class Success<T>(val data: T) : SshResult<T>
    data class HostKeyPrompt(val decision: HostKeyDecision) : SshResult<Nothing>
    data class Failure(val error: MoonHostError) : SshResult<Nothing>
}

/**
 * Real SSH/SFTP engine powered by com.github.mwiede:jsch (Ed25519/ECDSA/RSA SHA-2).
 * All operations execute off the UI thread with strict timeouts and host-key pinning.
 */
class TermuxSshClient(private val prefsStore: LocalPreferencesStore) {

    @Volatile
    private var activeSession: Session? = null

    @Volatile
    var lastLatencyMs: Long = -1L
        private set

    init {
        if (Security.getProvider("BC") == null) {
            runCatching { Security.addProvider(BouncyCastleProvider()) }
        }
    }

    val isConnected: Boolean
        get() = activeSession?.isConnected == true

    suspend fun connect(profile: TermuxConnectionProfile): SshResult<Long> = withContext(Dispatchers.IO) {
        disconnect()
        var pendingDecision: HostKeyDecision? = null
        try {
            val jsch = JSch()
            val hostKeyRepo = TermuxHostKeyRepository(
                prefsStore = prefsStore,
                targetHost = profile.host,
                targetPort = profile.port,
                onVerificationEvent = { pendingDecision = it }
            )
            jsch.hostKeyRepository = hostKeyRepo

            if (profile.authMethod == SshAuthMethod.PRIVATE_KEY) {
                val priv = profile.decryptedPrivateKey()
                if (priv.isBlank()) {
                    return@withContext SshResult.Failure(
                        MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, "Private key is empty.")
                    )
                }
                val pass = profile.decryptedPassphrase().takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
                jsch.addIdentity("moonhost_key", priv.toByteArray(Charsets.UTF_8), null, pass)
            }

            val session = jsch.getSession(profile.username.trim(), profile.host.trim(), profile.port)
            if (profile.authMethod == SshAuthMethod.PASSWORD) {
                session.setPassword(profile.decryptedPassword())
            }
            val config = Properties().apply {
                put("StrictHostKeyChecking", "yes")
                put("PreferredAuthentications", if (profile.authMethod == SshAuthMethod.PRIVATE_KEY) "publickey,keyboard-interactive,password" else "password,keyboard-interactive,publickey")
            }
            session.setConfig(config)
            session.timeout = 12_000
            session.serverAliveInterval = 15_000
            session.serverAliveCountMax = 3

            val start = System.currentTimeMillis()
            session.connect(12_000)
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            lastLatencyMs = latency
            activeSession = session
            SshResult.Success(latency)
        } catch (e: JSchException) {
            val decision = pendingDecision
            if (decision is HostKeyDecision.UnknownFirstUse || decision is HostKeyDecision.MismatchChanged) {
                return@withContext SshResult.HostKeyPrompt(decision)
            }
            val msg = e.message.orEmpty()
            val code = when {
                msg.contains("Auth fail", ignoreCase = true) || msg.contains("Auth cancel", ignoreCase = true) ->
                    MoonHostErrorCode.INVALID_CREDENTIALS
                msg.contains("HostKey has been changed", ignoreCase = true) ->
                    MoonHostErrorCode.HOST_KEY_CHANGED
                else -> MoonHostErrorCode.SSH_CONNECTION_FAILED
            }
            SshResult.Failure(MoonHostError.fromCode(code, msg.ifBlank { null }))
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        }
    }

    fun disconnect() {
        runCatching { activeSession?.disconnect() }
        activeSession = null
        lastLatencyMs = -1L
    }

    suspend fun exec(command: String, timeoutMs: Int = 20_000): SshResult<String> = withContext(Dispatchers.IO) {
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, "SSH session not connected."))
        var channel: ChannelExec? = null
        try {
            channel = session.openChannel("exec") as ChannelExec
            channel.setCommand(command)
            val out = ByteArrayOutputStream()
            val err = ByteArrayOutputStream()
            channel.inputStream = null
            channel.setOutputStream(out)
            channel.setErrStream(err)
            channel.connect(timeoutMs.coerceAtMost(15_000))
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!channel.isClosed && System.currentTimeMillis() < deadline) {
                Thread.sleep(50)
            }
            val stdout = out.toString(Charsets.UTF_8.name())
            val stderr = err.toString(Charsets.UTF_8.name())
            if (channel.exitStatus != 0 && stdout.isBlank() && stderr.isNotBlank()) {
                SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, stderr.trim()))
            } else {
                SshResult.Success(stdout.ifBlank { stderr }.trim())
            }
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        } finally {
            runCatching { channel?.disconnect() }
        }
    }

    suspend fun bootstrapMoonHost(): SshResult<Unit> = withContext(Dispatchers.IO) {
        when (val res = exec(TermuxScripts.bootstrapScript(), 25_000)) {
            is SshResult.Success -> {
                // Deploy supervisor, backup, scheduler & restore scripts idempotently
                writeTextFile("MoonHost/scripts/moonhost_supervisor.sh", TermuxScripts.SUPERVISOR_SCRIPT)
                writeTextFile("MoonHost/scripts/moonhost_backup.sh", TermuxScripts.BACKUP_SCRIPT)
                writeTextFile("MoonHost/scripts/moonhost_scheduler.sh", TermuxScripts.SCHEDULER_SCRIPT)
                writeTextFile("MoonHost/scripts/moonhost_restore.sh", TermuxScripts.RESTORE_SCRIPT)
                exec("chmod 700 \$HOME/MoonHost/scripts/moonhost_*.sh")
                SshResult.Success(Unit)
            }
            is SshResult.Failure -> res
            is SshResult.HostKeyPrompt -> res
        }
    }

    suspend fun probeHardwareAndEnv(): SshResult<HardwareMetrics> = withContext(Dispatchers.IO) {
        val probeCmd = """
            echo "MEMTOTAL:$(grep MemTotal /proc/meminfo 2>/dev/null | awk '{print ${'$'}2}' || echo 0)"
            echo "MEMAVAIL:$(grep MemAvailable /proc/meminfo 2>/dev/null | awk '{print ${'$'}2}' || echo 0)"
            echo "DISK:$(df -m "${'$'}HOME" 2>/dev/null | tail -n1 || echo '')"
            echo "CORES:$(nproc 2>/dev/null || echo 1)"
            echo "LOAD:$(cut -d' ' -f1-3 /proc/loadavg 2>/dev/null || echo 'N/A')"
            echo "ARCH:$(uname -m 2>/dev/null || echo 'unknown')"
            echo "JAVA:$(java -version 2>&1 | head -n1 || echo 'Not installed')"
            echo "TMUX:$(command -v tmux >/dev/null 2>&1 && echo 1 || echo 0)"
            echo "FLOCK:$(command -v flock >/dev/null 2>&1 && echo 1 || echo 0)"
            echo "MHDIR:$([ -d "${'$'}HOME/MoonHost" ] && echo 1 || echo 0)"
        """.trimIndent()
        when (val res = exec(probeCmd, 15_000)) {
            is SshResult.Success -> {
                val lines = res.data.lines()
                fun value(prefix: String) = lines.firstOrNull { it.startsWith("$prefix:") }?.removePrefix("$prefix:")?.trim().orEmpty()
                val memTotalMb = (value("MEMTOTAL").toLongOrNull() ?: 0L) / 1024L
                val memAvailMb = (value("MEMAVAIL").toLongOrNull() ?: 0L) / 1024L
                val diskParts = value("DISK").split(Regex("\\s+")).filter { it.isNotBlank() }
                val totalDisk = diskParts.getOrNull(1)?.toLongOrNull() ?: 0L
                val usedDisk = diskParts.getOrNull(2)?.toLongOrNull() ?: 0L
                val availDisk = diskParts.getOrNull(3)?.toLongOrNull() ?: 0L
                SshResult.Success(
                    HardwareMetrics(
                        totalRamMb = memTotalMb,
                        availableRamMb = memAvailMb,
                        totalDiskMb = totalDisk,
                        usedDiskMb = usedDisk,
                        availableDiskMb = availDisk,
                        cpuCores = value("CORES").toIntOrNull() ?: 1,
                        loadAverage = value("LOAD").ifBlank { "N/A" },
                        architecture = value("ARCH").ifBlank { "unknown" },
                        javaVersion = value("JAVA").ifBlank { "Not installed" },
                        hasTmux = value("TMUX") == "1",
                        hasFlock = value("FLOCK") == "1",
                        hasMoonHostDir = value("MHDIR") == "1"
                    )
                )
            }
            is SshResult.Failure -> res
            is SshResult.HostKeyPrompt -> res
        }
    }

    suspend fun reconcileServers(): SshResult<List<ReconciledServerState>> = withContext(Dispatchers.IO) {
        when (val res = exec("sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh reconcile", 15_000)) {
            is SshResult.Success -> {
                val states = res.data.lines()
                    .filter { it.startsWith("SRV|") }
                    .mapNotNull { line ->
                        val parts = line.split('|')
                        if (parts.size < 5) null
                        else ReconciledServerState(
                            serverId = parts[1],
                            isRunning = parts[2] == "RUNNING",
                            saveOffRecovered = parts[3] == "1",
                            hasInterruptedRestore = parts[4] == "1"
                        )
                    }
                SshResult.Success(states)
            }
            is SshResult.Failure -> res
            is SshResult.HostKeyPrompt -> res
        }
    }

    suspend fun startServer(serverId: String, fencingToken: Long, ramMb: Int, jarName: String = "server.jar"): SshResult<String> =
        exec(
            "sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh start ${Validators.shellQuote(serverId)} $fencingToken $ramMb ${Validators.shellQuote(jarName)}",
            20_000
        )

    suspend fun stopServer(serverId: String, fencingToken: Long): SshResult<String> =
        exec(
            "sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh stop ${Validators.shellQuote(serverId)} $fencingToken",
            35_000
        )

    suspend fun sendConsoleCommand(serverId: String, command: String): SshResult<String> =
        exec(
            "sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh send ${Validators.shellQuote(serverId)} ${Validators.shellQuote(command)}",
            10_000
        )

    suspend fun emergencyStopAllManaged(): SshResult<String> =
        exec("sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh emergency-stop-all", 45_000)

    suspend fun startDetachedBackup(serverId: String, fencingToken: Long, archiveName: String): SshResult<String> =
        exec(
            "nohup sh \$HOME/MoonHost/scripts/moonhost_backup.sh ${Validators.shellQuote(serverId)} $fencingToken ${Validators.shellQuote(archiveName)} > \$HOME/MoonHost/logs/backup_${Validators.shellQuote(serverId)}.log 2>&1 < /dev/null & echo BACKUP_DISPATCHED",
            10_000
        )

    suspend fun startDetachedRestore(serverId: String, archiveName: String, fencingToken: Long): SshResult<String> =
        exec(
            "sh \$HOME/MoonHost/scripts/moonhost_restore.sh ${Validators.shellQuote(serverId)} ${Validators.shellQuote(archiveName)} $fencingToken",
            60_000
        )

    suspend fun installBackupSchedule(serverId: String, intervalSeconds: Long, keepCount: Int = 5): SshResult<String> =
        exec(
            "mkdir -p \$HOME/MoonHost/config && " +
                "TSV=\$HOME/MoonHost/config/backup_schedules.tsv && " +
                "touch \"\$TSV\" && " +
                "grep -v -F -- ${Validators.shellQuote("${serverId}\t")} \"\$TSV\" > \"\$TSV.tmp\" 2>/dev/null || true && " +
                if (intervalSeconds > 0L) {
                    "printf '%s\\t%s\\t%s\\t0\\n' ${Validators.shellQuote(serverId)} $intervalSeconds $keepCount >> \"\$TSV.tmp\" && "
                } else {
                    ""
                } +
                "mv \"\$TSV.tmp\" \"\$TSV\" && echo SCHEDULE_UPDATED",
            10_000
        )

    suspend fun runSchedulerTick(): SshResult<String> =
        exec("sh \$HOME/MoonHost/scripts/moonhost_scheduler.sh once", 25_000)

    suspend fun listRemoteBackups(serverId: String): SshResult<List<RemoteFileEntry>> = withContext(Dispatchers.IO) {
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED))
        var sftp: ChannelSftp? = null
        try {
            sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(10_000)
            val target = "MoonHost/backups/$serverId"
            @Suppress("UNCHECKED_CAST")
            val entries = runCatching { sftp.ls(target) as Vector<ChannelSftp.LsEntry> }.getOrNull() ?: return@withContext SshResult.Success(emptyList())
            val list = entries
                .filter { !it.attrs.isDir && (it.filename.endsWith(".tar.gz") || it.filename.endsWith(".part")) }
                .map { entry ->
                    RemoteFileEntry(
                        name = entry.filename,
                        path = "$serverId/${entry.filename}",
                        isDirectory = false,
                        sizeBytes = entry.attrs.size,
                        modifiedEpochSec = entry.attrs.mTime.toLong()
                    )
                }
                .sortedByDescending { it.modifiedEpochSec }
            SshResult.Success(list)
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        } finally {
            runCatching { sftp?.disconnect() }
        }
    }

    /**
     * Live streaming tail of the server's latest.log over SSH (read-only, never fake logs).
     */
    fun streamConsoleLines(serverId: String): Flow<String> = flow {
        val session = activeSession?.takeIf { it.isConnected } ?: return@flow
        var channel: ChannelExec? = null
        try {
            channel = session.openChannel("exec") as ChannelExec
            val logPath = "\$HOME/MoonHost/servers/${Validators.shellQuote(serverId)}/logs/latest.log"
            channel.setCommand("touch $logPath && tail -n 150 -F $logPath")
            val input = channel.inputStream
            channel.connect(10_000)
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                while (channel.isConnected) {
                    val line = reader.readLine() ?: break
                    emit(line)
                }
            }
        } catch (_: Exception) {
            // Stream terminates cleanly when SSH drops or collector cancels
        } finally {
            runCatching { channel?.disconnect() }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun listRemoteFiles(serverId: String, subPath: String = ""): SshResult<List<RemoteFileEntry>> = withContext(Dispatchers.IO) {
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED))
        val cleanSub = subPath.trim('/')
        if (cleanSub.isNotEmpty() && !Validators.isValidPathInsideRoot("/MoonHost/servers/$serverId", cleanSub)) {
            return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Path escapes server root."))
        }
        var sftp: ChannelSftp? = null
        try {
            sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(10_000)
            val target = if (cleanSub.isEmpty()) "MoonHost/servers/$serverId" else "MoonHost/servers/$serverId/$cleanSub"
            @Suppress("UNCHECKED_CAST")
            val entries = sftp.ls(target) as Vector<ChannelSftp.LsEntry>
            val list = entries
                .filter { it.filename != "." && it.filename != ".." }
                .map { entry ->
                    RemoteFileEntry(
                        name = entry.filename,
                        path = if (cleanSub.isEmpty()) entry.filename else "$cleanSub/${entry.filename}",
                        isDirectory = entry.attrs.isDir,
                        sizeBytes = entry.attrs.size,
                        modifiedEpochSec = entry.attrs.mTime.toLong()
                    )
                }
                .sortedWith(compareByDescending<RemoteFileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
            SshResult.Success(list)
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        } finally {
            runCatching { sftp?.disconnect() }
        }
    }

    suspend fun writeTextFile(relativePathFromHome: String, content: String): SshResult<Unit> = withContext(Dispatchers.IO) {
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED))
        var sftp: ChannelSftp? = null
        try {
            sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(10_000)
            ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)).use { stream ->
                sftp.put(stream, relativePathFromHome)
            }
            SshResult.Success(Unit)
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        } finally {
            runCatching { sftp?.disconnect() }
        }
    }

    suspend fun readTextFile(relativePathFromHome: String, maxBytes: Long = 512_000L): SshResult<String> = withContext(Dispatchers.IO) {
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED))
        var sftp: ChannelSftp? = null
        try {
            sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(10_000)
            val input: InputStream = sftp.get(relativePathFromHome)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            input.use { stream ->
                while (true) {
                    val r = stream.read(buf)
                    if (r == -1) break
                    total += r
                    if (total > maxBytes) break
                    out.write(buf, 0, r)
                }
            }
            SshResult.Success(out.toString(Charsets.UTF_8.name()))
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        } finally {
            runCatching { sftp?.disconnect() }
        }
    }
}
