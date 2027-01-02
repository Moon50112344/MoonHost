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

data class TermuxPortCheckResult(
    val host: String,
    val port: Int,
    val isOpen: Boolean,
    val toolUsed: String,
    val rawOutput: String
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

    @Volatile
    private var scriptsVerifiedRev: Int = -1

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
        scriptsVerifiedRev = -1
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
            is SshResult.Success -> deployAllScripts()
            is SshResult.Failure -> res
            is SshResult.HostKeyPrompt -> res
        }
    }

    private suspend fun deployAllScripts(): SshResult<Unit> = withContext(Dispatchers.IO) {
        val mkdirRes = exec("mkdir -p \"\$HOME/MoonHost/scripts\" && chmod 700 \"\$HOME/MoonHost/scripts\"", 10_000)
        if (mkdirRes is SshResult.Failure) return@withContext mkdirRes
        if (mkdirRes is SshResult.HostKeyPrompt) return@withContext mkdirRes
        val w1 = writeTextFile("MoonHost/scripts/moonhost_supervisor.sh", TermuxScripts.SUPERVISOR_SCRIPT)
        if (w1 is SshResult.Failure) return@withContext w1
        val w2 = writeTextFile("MoonHost/scripts/moonhost_backup.sh", TermuxScripts.BACKUP_SCRIPT)
        if (w2 is SshResult.Failure) return@withContext w2
        val w3 = writeTextFile("MoonHost/scripts/moonhost_scheduler.sh", TermuxScripts.SCHEDULER_SCRIPT)
        if (w3 is SshResult.Failure) return@withContext w3
        val w4 = writeTextFile("MoonHost/scripts/moonhost_restore.sh", TermuxScripts.RESTORE_SCRIPT)
        if (w4 is SshResult.Failure) return@withContext w4
        val chmodRes = exec("chmod 700 \"\$HOME/MoonHost/scripts/\"moonhost_*.sh", 10_000)
        if (chmodRes is SshResult.Failure) return@withContext chmodRes
        scriptsVerifiedRev = TermuxScripts.SUPERVISOR_REVISION
        SshResult.Success(Unit)
    }

    /**
     * Checks whether the Termux device already has the latest MoonHost supervisor/backup/restore
     * scripts (MOONHOST_SUPERVISOR_REV). If missing or outdated (e.g., older scripts that leaked
     * flock FD 9 onto tmux), transparently re-deploys them without any manual user steps.
     */
    suspend fun ensureSupervisorScriptsFresh(): SshResult<Unit> = withContext(Dispatchers.IO) {
        if (scriptsVerifiedRev == TermuxScripts.SUPERVISOR_REVISION) {
            return@withContext SshResult.Success(Unit)
        }
        val revMarker = "MOONHOST_SUPERVISOR_REV=${TermuxScripts.SUPERVISOR_REVISION}"
        val checkCmd = "grep -qF ${Validators.shellQuote(revMarker)} \"\$HOME/MoonHost/scripts/moonhost_supervisor.sh\" 2>/dev/null && echo REV_OK || echo REV_OUTDATED"
        when (val check = exec(checkCmd, 10_000)) {
            is SshResult.Success -> {
                if (check.data.contains("REV_OK")) {
                    scriptsVerifiedRev = TermuxScripts.SUPERVISOR_REVISION
                    SshResult.Success(Unit)
                } else {
                    deployAllScripts()
                }
            }
            is SshResult.Failure -> check
            is SshResult.HostKeyPrompt -> check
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

    suspend fun startServer(serverId: String, fencingToken: Long, ramMb: Int, jarName: String = "server.jar"): SshResult<String> {
        when (val fresh = ensureSupervisorScriptsFresh()) {
            is SshResult.Failure -> return fresh
            is SshResult.HostKeyPrompt -> return fresh
            is SshResult.Success -> Unit
        }
        return exec(
            "sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh start ${Validators.shellQuote(serverId)} $fencingToken $ramMb ${Validators.shellQuote(jarName)}",
            25_000
        )
    }

    suspend fun stopServer(serverId: String, fencingToken: Long): SshResult<String> {
        when (val fresh = ensureSupervisorScriptsFresh()) {
            is SshResult.Failure -> return fresh
            is SshResult.HostKeyPrompt -> return fresh
            is SshResult.Success -> Unit
        }
        return exec(
            "sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh stop ${Validators.shellQuote(serverId)} $fencingToken",
            40_000
        )
    }

    suspend fun sendConsoleCommand(serverId: String, command: String): SshResult<String> =
        exec(
            "sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh send ${Validators.shellQuote(serverId)} ${Validators.shellQuote(command)}",
            10_000
        )

    suspend fun emergencyStopAllManaged(): SshResult<String> {
        when (val fresh = ensureSupervisorScriptsFresh()) {
            is SshResult.Failure -> return fresh
            is SshResult.HostKeyPrompt -> return fresh
            is SshResult.Success -> Unit
        }
        return exec("sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh emergency-stop-all", 45_000)
    }

    suspend fun deleteServer(serverId: String, fencingToken: Long): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server directory ID."))
        }
        when (val fresh = ensureSupervisorScriptsFresh()) {
            is SshResult.Failure -> return fresh
            is SshResult.HostKeyPrompt -> return fresh
            is SshResult.Success -> Unit
        }
        return exec(
            "sh \$HOME/MoonHost/scripts/moonhost_supervisor.sh delete ${Validators.shellQuote(serverId)} $fencingToken",
            40_000
        )
    }

    suspend fun startDetachedBackup(serverId: String, fencingToken: Long, archiveName: String): SshResult<String> =
        exec(
            "nohup sh \$HOME/MoonHost/scripts/moonhost_backup.sh ${Validators.shellQuote(serverId)} $fencingToken ${Validators.shellQuote(archiveName)} > \$HOME/MoonHost/logs/backup_${Validators.shellQuote(serverId)}.log 2>&1 < /dev/null & echo BACKUP_DISPATCHED",
            10_000
        )

    suspend fun createBackupBlocking(serverId: String, fencingToken: Long, archiveName: String): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId) || !Validators.isValidArchiveName(archiveName)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server or archive name."))
        }
        return exec(
            "sh \$HOME/MoonHost/scripts/moonhost_backup.sh ${Validators.shellQuote(serverId)} $fencingToken ${Validators.shellQuote(archiveName)}",
            180_000
        )
    }

    suspend fun downloadBackupFile(
        serverId: String,
        archiveName: String,
        destFile: java.io.File,
        maxBytes: Long = 512L * 1024L * 1024L
    ): SshResult<java.io.File> = withContext(Dispatchers.IO) {
        if (!Validators.isValidServerDirName(serverId) || !Validators.isValidArchiveName(archiveName)) {
            return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid backup path."))
        }
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED))
        var sftp: ChannelSftp? = null
        try {
            sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(12_000)
            val remotePath = "MoonHost/backups/$serverId/$archiveName"
            destFile.parentFile?.mkdirs()
            val input = sftp.get(remotePath)
            val buf = ByteArray(16_384)
            var total = 0L
            input.use { stream ->
                destFile.outputStream().use { out ->
                    while (true) {
                        val read = stream.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > maxBytes) {
                            error("Backup archive exceeds 512 MB direct Drive export limit.")
                        }
                        out.write(buf, 0, read)
                    }
                }
            }
            if (total <= 0L) {
                destFile.delete()
                return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, "Backup archive is empty."))
            }
            SshResult.Success(destFile)
        } catch (e: Exception) {
            runCatching { destFile.delete() }
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        } finally {
            runCatching { sftp?.disconnect() }
        }
    }

    suspend fun startDetachedRestore(serverId: String, archiveName: String, fencingToken: Long): SshResult<String> {
        when (val fresh = ensureSupervisorScriptsFresh()) {
            is SshResult.Failure -> return fresh
            is SshResult.HostKeyPrompt -> return fresh
            is SshResult.Success -> Unit
        }
        return exec(
            "sh \$HOME/MoonHost/scripts/moonhost_restore.sh ${Validators.shellQuote(serverId)} ${Validators.shellQuote(archiveName)} $fencingToken",
            60_000
        )
    }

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
        val cleanRel = relativePathFromHome.trim().trimStart('/')
        if (cleanRel.isEmpty() || cleanRel.contains("..")) {
            return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid target file path."))
        }
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val bytes = normalized.toByteArray(Charsets.UTF_8)
        val parent = cleanRel.substringBeforeLast('/', "")
        if (parent.isNotEmpty()) {
            exec("mkdir -p \"${'$'}HOME/\"${Validators.shellQuote(parent)}", 10_000)
        }
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, "SSH session not connected."))

        // Primary: SFTP put
        var sftp: ChannelSftp? = null
        val sftpError: String? = try {
            sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(10_000)
            ByteArrayInputStream(bytes).use { stream ->
                sftp.put(stream, cleanRel)
            }
            null
        } catch (e: Exception) {
            e.message ?: "SFTP write error"
        } finally {
            runCatching { sftp?.disconnect() }
        }
        if (sftpError == null) {
            return@withContext SshResult.Success(Unit)
        }

        // Fallback: safe base64 stdin pipe over exec channel (zero shell injection, handles special chars)
        var channel: ChannelExec? = null
        try {
            val targetPath = "\"${'$'}HOME/\"${Validators.shellQuote(cleanRel)}"
            channel = session.openChannel("exec") as ChannelExec
            val tmpPath = "\"${'$'}HOME/\"${Validators.shellQuote("$cleanRel.mh_tmp")}"
            channel.setCommand("base64 -d > $tmpPath && mv -f $tmpPath $targetPath && echo WRITE_OK")
            val out = ByteArrayOutputStream()
            val err = ByteArrayOutputStream()
            val stdin = channel.outputStream
            channel.setOutputStream(out)
            channel.setErrStream(err)
            channel.connect(10_000)
            val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            stdin.write(b64.toByteArray(Charsets.US_ASCII))
            stdin.flush()
            stdin.close()
            val deadline = System.currentTimeMillis() + 15_000L
            while (!channel.isClosed && System.currentTimeMillis() < deadline) {
                Thread.sleep(40)
            }
            val stdout = out.toString(Charsets.UTF_8.name())
            if (stdout.contains("WRITE_OK")) {
                SshResult.Success(Unit)
            } else {
                val stderr = err.toString(Charsets.UTF_8.name()).ifBlank { sftpError }
                SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, "Failed to write file: $stderr"))
            }
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message ?: sftpError))
        } finally {
            runCatching { channel?.disconnect() }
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

    /**
     * Downloads ONLY the single chosen server software JAR into ~/MoonHost/servers/<serverId>/.
     * Never downloads a bundle of all software.
     */
    suspend fun installSingleServerJar(
        serverId: String,
        softwareId: String,
        mcVersion: String,
        jarUrl: String
    ): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server directory ID."))
        }
        val cleanUrl = jarUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.UNSAFE_URL_BLOCKED, "Only HTTPS download URLs are permitted."))
        }
        val dirQ = Validators.shellQuote(serverId)
        val urlQ = Validators.shellQuote(cleanUrl)
        val verQ = Validators.shellQuote(mcVersion.trim())
        val cmd = when (softwareId.trim().uppercase()) {
            "SPIGOT_BUKKIT", "SPIGOT/BUKKIT", "SPIGOT", "CRAFTBUKKIT", "BUKKIT" -> {
                val compileCraftBukkit = softwareId.equals("CRAFTBUKKIT", true) || softwareId.equals("BUKKIT", true)
                val targetFlag = if (compileCraftBukkit) "--compile craftbukkit" else "--compile spigot"
                val jarGlob = if (compileCraftBukkit) "craftbukkit-*.jar" else "spigot-*.jar"
                """
                    export DEBIAN_FRONTEND=noninteractive
                    BT_MISSING=""
                    command -v git >/dev/null 2>&1 || BT_MISSING="${'$'}BT_MISSING git"
                    command -v curl >/dev/null 2>&1 || BT_MISSING="${'$'}BT_MISSING curl"
                    command -v patch >/dev/null 2>&1 || BT_MISSING="${'$'}BT_MISSING patch"
                    command -v bash >/dev/null 2>&1 || BT_MISSING="${'$'}BT_MISSING bash"
                    command -v tar >/dev/null 2>&1 || BT_MISSING="${'$'}BT_MISSING tar"
                    command -v java >/dev/null 2>&1 || BT_MISSING="${'$'}BT_MISSING openjdk-21"
                    if [ -n "${'$'}BT_MISSING" ]; then
                      pkg install -y ${'$'}BT_MISSING || (pkg update -y && pkg install -y ${'$'}BT_MISSING) || (pkg install -y $(echo "${'$'}BT_MISSING" | sed 's/openjdk-21/openjdk-17/g') || true)
                    fi
                    mkdir -p "${'$'}HOME/MoonHost/servers/"$dirQ && \
                    mkdir -p "${'$'}HOME/MoonHost/temp/bt_"$dirQ && \
                    cd "${'$'}HOME/MoonHost/temp/bt_"$dirQ && \
                    git config --global --unset core.autocrlf 2>/dev/null || true && \
                    curl -fsSL -o BuildTools.jar $urlQ && \
                    java -Xmx1536M -jar BuildTools.jar --rev $verQ $targetFlag && \
                    BUILT_JAR=$(ls -1t $jarGlob 2>/dev/null | head -n1 || true) && \
                    [ -n "${'$'}BUILT_JAR" ] && \
                    cp -f "${'$'}BUILT_JAR" "${'$'}HOME/MoonHost/servers/"$dirQ/server.jar && \
                    echo "SINGLE_JAR_OK"
                """.trimIndent()
            }
            "BEDROCK", "BEDROCK_PREVIEW" -> """
                export DEBIAN_FRONTEND=noninteractive
                (command -v curl >/dev/null 2>&1 && command -v unzip >/dev/null 2>&1) || pkg install -y curl unzip || (pkg update -y && pkg install -y curl unzip)
                mkdir -p "${'$'}HOME/MoonHost/servers/"$dirQ && \
                cd "${'$'}HOME/MoonHost/servers/"$dirQ && \
                curl -fsSL -o bedrock-server.zip $urlQ && \
                unzip -o bedrock-server.zip && \
                rm -f bedrock-server.zip && \
                chmod +x bedrock_server 2>/dev/null || true && \
                echo "SINGLE_JAR_OK"
            """.trimIndent()
            "FORGE", "NEOFORGE" -> """
                export DEBIAN_FRONTEND=noninteractive
                (command -v curl >/dev/null 2>&1 && command -v java >/dev/null 2>&1) || pkg install -y curl openjdk-21 || (pkg update -y && pkg install -y curl openjdk-17)
                mkdir -p "${'$'}HOME/MoonHost/servers/"$dirQ && \
                cd "${'$'}HOME/MoonHost/servers/"$dirQ && \
                curl -fsSL -o installer.jar $urlQ && \
                java -jar installer.jar --installServer && \
                echo "SINGLE_JAR_OK"
            """.trimIndent()
            "QUILT" -> """
                export DEBIAN_FRONTEND=noninteractive
                (command -v curl >/dev/null 2>&1 && command -v java >/dev/null 2>&1) || pkg install -y curl openjdk-21 || (pkg update -y && pkg install -y curl openjdk-17)
                mkdir -p "${'$'}HOME/MoonHost/servers/"$dirQ && \
                cd "${'$'}HOME/MoonHost/servers/"$dirQ && \
                curl -fsSL -o quilt-installer.jar $urlQ && \
                java -jar quilt-installer.jar install server $verQ --download-server && \
                echo "SINGLE_JAR_OK"
            """.trimIndent()
            else -> """
                export DEBIAN_FRONTEND=noninteractive
                command -v curl >/dev/null 2>&1 || pkg install -y curl || (pkg update -y && pkg install -y curl)
                mkdir -p "${'$'}HOME/MoonHost/servers/"$dirQ && \
                cd "${'$'}HOME/MoonHost/servers/"$dirQ && \
                curl -fsSL -o server.jar.part $urlQ && \
                mv -f server.jar.part server.jar && \
                ls -lh server.jar && \
                echo "SINGLE_JAR_OK"
            """.trimIndent()
        }
        return exec(cmd, timeoutMs = 420_000)
    }

    /**
     * Safely deletes ONLY a validated world folder inside the server directory so Minecraft regenerates it cleanly.
     */
    suspend fun deleteWorldFolder(serverId: String, worldFolderName: String): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId) || !Validators.isValidWorldFolderName(worldFolderName)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server or world folder name."))
        }
        val srvQ = Validators.shellQuote(serverId)
        val worldQ = Validators.shellQuote(worldFolderName.trim())
        return exec(
            "rm -rf \"${'$'}HOME/MoonHost/servers/\"$srvQ/$worldQ && echo WORLD_DELETED",
            timeoutMs = 20_000
        )
    }

    suspend fun createRemoteDirectory(serverId: String, subPath: String): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val cleanSub = subPath.trim('/')
        if (cleanSub.isEmpty() || !Validators.isValidPathInsideRoot("/MoonHost/servers/$serverId", cleanSub)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid directory path."))
        }
        val fullQ = Validators.shellQuote(cleanSub)
        val srvQ = Validators.shellQuote(serverId)
        return exec("mkdir -p \"${'$'}HOME/MoonHost/servers/\"$srvQ/$fullQ && echo DIR_CREATED", 15_000)
    }

    suspend fun deleteRemoteEntry(serverId: String, subPath: String): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val cleanSub = subPath.trim('/')
        val protected = setOf(".lock", ".mh_op.lock", ".backup.lock", ".moonhost_run.json", ".backup_state.json", ".restore_state.json", ".fencing_token")
        if (cleanSub.isEmpty() || cleanSub in protected || !Validators.isValidPathInsideRoot("/MoonHost/servers/$serverId", cleanSub)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Cannot delete protected or invalid path."))
        }
        val fullQ = Validators.shellQuote(cleanSub)
        val srvQ = Validators.shellQuote(serverId)
        return exec("rm -rf \"${'$'}HOME/MoonHost/servers/\"$srvQ/$fullQ && echo ENTRY_DELETED", 20_000)
    }

    /**
     * Checks whether a runnable server JAR or Forge/NeoForge run.sh exists for the server.
     */
    suspend fun checkServerJarExists(serverId: String): SshResult<Boolean> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val srvQ = Validators.shellQuote(serverId)
        val cmd = "DIR=\"${'$'}HOME/MoonHost/servers/\"$srvQ; " +
            "if [ -s \"${'$'}DIR/server.jar\" ] || [ -s \"${'$'}DIR/run.sh\" ]; then echo JAR_PRESENT; else echo JAR_MISSING; fi"
        return when (val res = exec(cmd, 10_000)) {
            is SshResult.Success -> SshResult.Success(res.data.contains("JAR_PRESENT"))
            is SshResult.Failure -> res
            is SshResult.HostKeyPrompt -> res
        }
    }

    /**
     * Checks and automatically installs missing Termux packages strictly WITHOUT root
     * (pkg operates inside $PREFIX only — zero su/sudo commands).
     */
    suspend fun ensureNonRootPrerequisites(
        javaMajor: Int,
        includeBuildTools: Boolean = false
    ): SshResult<String> {
        val javaPkg = if (javaMajor >= 21) "openjdk-21" else "openjdk-17"
        val extraBuildToolsCheck = if (includeBuildTools) {
            """
            command -v patch >/dev/null 2>&1 || MISSING="${'$'}MISSING patch"
            command -v bash >/dev/null 2>&1 || MISSING="${'$'}MISSING bash"
            """.trimIndent()
        } else ""
        val cmd = """
            export DEBIAN_FRONTEND=noninteractive
            MISSING=""
            command -v tmux >/dev/null 2>&1 || MISSING="${'$'}MISSING tmux"
            command -v flock >/dev/null 2>&1 || MISSING="${'$'}MISSING util-linux"
            command -v curl >/dev/null 2>&1 || MISSING="${'$'}MISSING curl"
            command -v tar >/dev/null 2>&1 || MISSING="${'$'}MISSING tar"
            command -v gzip >/dev/null 2>&1 || MISSING="${'$'}MISSING gzip"
            command -v unzip >/dev/null 2>&1 || MISSING="${'$'}MISSING unzip"
            command -v git >/dev/null 2>&1 || MISSING="${'$'}MISSING git"
            command -v nc >/dev/null 2>&1 || MISSING="${'$'}MISSING netcat-openbsd"
            command -v pgrep >/dev/null 2>&1 || MISSING="${'$'}MISSING procps"
            command -v ssh >/dev/null 2>&1 || MISSING="${'$'}MISSING openssh"
            $extraBuildToolsCheck
            if ! command -v java >/dev/null 2>&1; then
              MISSING="${'$'}MISSING $javaPkg"
            fi
            if [ -n "${'$'}MISSING" ]; then
              echo "INSTALLING:${'$'}MISSING"
              if ! pkg install -y ${'$'}MISSING; then
                pkg update -y || true
                if ! pkg install -y ${'$'}MISSING; then
                  CLEAN_MISSING=$(echo "${'$'}MISSING" | sed 's/openjdk-21/openjdk-17/g')
                  pkg install -y ${'$'}CLEAN_MISSING || true
                fi
              fi
              echo "PREREQS_INSTALLED:${'$'}MISSING"
            else
              echo "PREREQS_OK"
            fi
        """.trimIndent()
        return exec(cmd, timeoutMs = 240_000)
    }

    /**
     * Checks whether a Minecraft server TCP port is actually listening/reachable from Termux
     * using `nc -zv -w 3 <host> <port>` (auto-installing netcat-openbsd non-root if missing,
     * with a python3 TCP fallback).
     */
    suspend fun checkPortWithNc(host: String, port: Int): SshResult<TermuxPortCheckResult> {
        val cleanHost = host.trim().ifBlank { "127.0.0.1" }
        val safePort = port.coerceIn(1, 65535)
        if (!Validators.isValidPublicHost(cleanHost)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, "Invalid host for port check."))
        }
        val hostQ = Validators.shellQuote(cleanHost)
        val cmd = """
            export DEBIAN_FRONTEND=noninteractive
            if ! command -v nc >/dev/null 2>&1; then
              pkg install -y netcat-openbsd >/dev/null 2>&1 || true
            fi
            if command -v nc >/dev/null 2>&1; then
              OUT=$(nc -zv -w 3 $hostQ $safePort 2>&1)
              RC=$?
              echo "TOOL:nc"
              echo "RC:${'$'}RC"
              echo "${'$'}OUT"
            elif command -v python3 >/dev/null 2>&1; then
              OUT=$(python3 -c "import socket,sys; s=socket.socket(); s.settimeout(3); rc=s.connect_ex((sys.argv[1], int(sys.argv[2]))); s.close(); print('open' if rc==0 else 'closed'); sys.exit(0 if rc==0 else 1)" $hostQ $safePort 2>&1)
              RC=$?
              echo "TOOL:python3"
              echo "RC:${'$'}RC"
              echo "${'$'}OUT"
            else
              echo "TOOL:sh"
              echo "RC:2"
              echo "nc is not available and netcat-openbsd could not be installed."
            fi
        """.trimIndent()
        return when (val res = exec(cmd, timeoutMs = 20_000)) {
            is SshResult.Success -> {
                val lines = res.data.lines()
                val tool = lines.firstOrNull { it.startsWith("TOOL:") }?.removePrefix("TOOL:")?.trim().orEmpty().ifBlank { "nc" }
                val rc = lines.firstOrNull { it.startsWith("RC:") }?.removePrefix("RC:")?.trim()?.toIntOrNull() ?: 1
                val detail = lines.filterNot { it.startsWith("TOOL:") || it.startsWith("RC:") }.joinToString(" ").trim()
                SshResult.Success(
                    TermuxPortCheckResult(
                        host = cleanHost,
                        port = safePort,
                        isOpen = rc == 0,
                        toolUsed = tool,
                        rawOutput = detail.ifBlank { if (rc == 0) "Port $safePort open" else "Port $safePort closed" }
                    )
                )
            }
            is SshResult.Failure -> res
            is SshResult.HostKeyPrompt -> res
        }
    }

    /**
     * Ensures a remote directory inside ~/MoonHost/... exists via SSH mkdir -p (non-root).
     */
    suspend fun ensureRemoteDir(relativePathFromHome: String): SshResult<String> {
        val clean = relativePathFromHome.trim('/')
        if (clean.isEmpty() || clean.contains("..") || !clean.startsWith("MoonHost/")) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid MoonHost directory path."))
        }
        return exec("mkdir -p \"${'$'}HOME/\"${Validators.shellQuote(clean)} && echo MKDIR_OK", 15_000)
    }

    /**
     * Uploads a real local InputStream via SFTP into ~/MoonHost/... with a strict byte cap.
     */
    suspend fun uploadLocalStream(
        relativePathFromHome: String,
        input: InputStream,
        maxBytes: Long = 250L * 1024L * 1024L
    ): SshResult<Long> = withContext(Dispatchers.IO) {
        val clean = relativePathFromHome.trim('/')
        if (clean.isEmpty() || clean.contains("..") || !clean.startsWith("MoonHost/")) {
            return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid upload path."))
        }
        val session = activeSession?.takeIf { it.isConnected }
            ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED))
        var sftp: ChannelSftp? = null
        try {
            val parent = clean.substringBeforeLast('/', "")
            if (parent.isNotEmpty()) {
                exec("mkdir -p \"${'$'}HOME/\"${Validators.shellQuote(parent)}", 10_000)
            }
            sftp = session.openChannel("sftp") as ChannelSftp
            sftp.connect(12_000)
            var totalBytes = 0L
            val countingStream = object : InputStream() {
                override fun read(): Int {
                    val b = input.read()
                    if (b >= 0) {
                        totalBytes++
                        if (totalBytes > maxBytes) error("File exceeds ${maxBytes / (1024 * 1024)} MB upload cap.")
                    }
                    return b
                }

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = input.read(b, off, len)
                    if (n > 0) {
                        totalBytes += n
                        if (totalBytes > maxBytes) error("File exceeds ${maxBytes / (1024 * 1024)} MB upload cap.")
                    }
                    return n
                }
            }
            sftp.put(countingStream, clean)
            SshResult.Success(totalBytes)
        } catch (e: Exception) {
            SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, e.message))
        } finally {
            runCatching { sftp?.disconnect() }
        }
    }

    /**
     * Extracts an already-validated ZIP archive uploaded to ~/MoonHost/temp/<tempZipName>
     * into ~/MoonHost/servers/<serverId>/<subPath>/ using non-root Termux tools (unzip or python3),
     * then removes the temporary ZIP file.
     */
    suspend fun extractUploadedZip(
        serverId: String,
        subPath: String,
        tempZipName: String
    ): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val cleanZip = tempZipName.trim().substringAfterLast('/')
        if (cleanZip.isEmpty() || cleanZip.contains("..") || !cleanZip.endsWith(".zip", true)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid archive filename."))
        }
        val cleanSub = subPath.trim('/')
        if (cleanSub.isNotEmpty() && !Validators.isValidPathInsideRoot("/MoonHost/servers/$serverId", cleanSub)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Target path escapes server root."))
        }
        val srvQ = Validators.shellQuote(serverId)
        val zipQ = Validators.shellQuote(cleanZip)
        val destExpr = if (cleanSub.isEmpty()) {
            "\"${'$'}HOME/MoonHost/servers/\"$srvQ"
        } else {
            "\"${'$'}HOME/MoonHost/servers/\"$srvQ/${Validators.shellQuote(cleanSub)}"
        }
        val cmd = """
            ZIP="${'$'}HOME/MoonHost/temp/"$zipQ
            DEST=$destExpr
            mkdir -p "${'$'}DEST"
            if command -v unzip >/dev/null 2>&1; then
              unzip -oq "${'$'}ZIP" -d "${'$'}DEST"
            elif command -v python3 >/dev/null 2>&1; then
              python3 -m zipfile -e "${'$'}ZIP" "${'$'}DEST"
            else
              pkg install -y unzip && unzip -oq "${'$'}ZIP" -d "${'$'}DEST"
            fi
            rm -f "${'$'}ZIP"
            echo "ZIP_EXTRACT_OK"
        """.trimIndent()
        return exec(cmd, timeoutMs = 120_000)
    }

    /**
     * Downloads a compatible plugin or mod JAR directly into Termux
     * ~/MoonHost/servers/<serverId>/<plugins|mods>/<safeFileName> using non-root curl.
     */
    suspend fun installAddonJarToServer(
        serverId: String,
        targetFolder: String,
        fileName: String,
        downloadUrl: String
    ): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val folder = if (targetFolder.equals("mods", true)) "mods" else "plugins"
        val cleanUrl = downloadUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.UNSAFE_URL_BLOCKED, "Only HTTPS URLs are allowed."))
        }
        val safeName = fileName.trim().substringAfterLast('/')
            .replace(Regex("[^A-Za-z0-9._+-]"), "_")
            .take(120)
        if (safeName.isBlank() || safeName.contains("..") || (!safeName.endsWith(".jar", true) && !safeName.endsWith(".zip", true))) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid addon filename."))
        }
        val srvQ = Validators.shellQuote(serverId)
        val fileQ = Validators.shellQuote(safeName)
        val urlQ = Validators.shellQuote(cleanUrl)
        val cmd = """
            command -v curl >/dev/null 2>&1 || pkg install -y curl
            DIR="${'$'}HOME/MoonHost/servers/"$srvQ/$folder
            mkdir -p "${'$'}DIR"
            curl -fsSL -o "${'$'}DIR/"$fileQ.part $urlQ && \
            mv -f "${'$'}DIR/"$fileQ.part "${'$'}DIR/"$fileQ && \
            ls -lh "${'$'}DIR/"$fileQ && \
            echo "ADDON_INSTALL_OK"
        """.trimIndent()
        return exec(cmd, timeoutMs = 90_000)
    }

    /**
     * Launches a real free Pinggy TCP tunnel (free.pinggy.io:443, zero token/password/account required)
     * inside a detached tmux session and logs output to ~/MoonHost/logs/tunnel_<serverId>.log.
     * Automatically installs openssh/tmux via Termux pkg if missing (non-root).
     */
    suspend fun startPinggyTunnel(serverId: String, localPort: Int): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val safePort = localPort.coerceIn(1, 65535)
        val sess = "mh_tun_$serverId"
        val sessQ = Validators.shellQuote(sess)
        val logQ = Validators.shellQuote("tunnel_${serverId}.log")
        val cmd = """
            export DEBIAN_FRONTEND=noninteractive
            (command -v ssh >/dev/null 2>&1 && command -v tmux >/dev/null 2>&1) || pkg install -y openssh tmux || (pkg update -y && pkg install -y openssh tmux)
            mkdir -p "${'$'}HOME/MoonHost/logs" && \
            LOG="${'$'}HOME/MoonHost/logs/"$logQ && \
            tmux kill-session -t $sessQ 2>/dev/null || true && \
            : > "${'$'}LOG" && \
            tmux new-session -d -s $sessQ "ssh -tt -p 443 -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -o ServerAliveInterval=30 -R0:localhost:$safePort tcp@free.pinggy.io > \"${'$'}LOG\" 2>&1" && \
            sleep 4 && \
            cat "${'$'}LOG" 2>/dev/null || echo "TUNNEL_STARTED"
        """.trimIndent()
        return exec(cmd, 35_000)
    }

    suspend fun stopPinggyTunnel(serverId: String): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val sessQ = Validators.shellQuote("mh_tun_$serverId")
        return exec("tmux kill-session -t $sessQ 2>/dev/null || true; echo TUNNEL_STOPPED", 10_000)
    }

    suspend fun fetchTunnelLog(serverId: String): SshResult<String> {
        if (!Validators.isValidServerDirName(serverId)) {
            return SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid server ID."))
        }
        val sessQ = Validators.shellQuote("mh_tun_$serverId")
        val logQ = Validators.shellQuote("tunnel_${serverId}.log")
        return exec(
            "RUNNING=$(tmux has-session -t $sessQ 2>/dev/null && echo 1 || echo 0); " +
                "echo \"TUN_RUNNING:${'$'}RUNNING\"; " +
                "cat \"${'$'}HOME/MoonHost/logs/\"$logQ 2>/dev/null | tail -n 60 || true",
            10_000
        )
    }
}
