package com.example.core.common

enum class MoonHostErrorCode {
    SSH_CONNECTION_FAILED,
    TERMUX_NOT_AVAILABLE,
    INVALID_CREDENTIALS,
    HOST_KEY_CHANGED,
    HOST_KEY_REJECTED,
    INSUFFICIENT_STORAGE,
    INSUFFICIENT_MEMORY,
    JAVA_NOT_FOUND,
    SOFTWARE_DOWNLOAD_FAILED,
    SERVER_START_FAILED,
    DUPLICATE_SERVER_RUNNING,
    BACKUP_FAILED,
    RESTORE_FAILED,
    ZIP_INVALID,
    INCOMPATIBLE_MOD,
    INCOMPATIBLE_PLUGIN_LOADER,
    UNSUPPORTED_SOURCE_URL,
    UNSAFE_URL_BLOCKED,
    DOWNLOAD_SIZE_EXCEEDED,
    CHECKSUM_MISMATCH,
    PERMISSION_DENIED,
    STALE_FENCING_TOKEN,
    DEVICE_LOCK_BUSY,
    UNSUPPORTED_EMAIL_DOMAIN,
    OTP_BACKEND_NOT_CONFIGURED,
    OTP_INVALID,
    OTP_EXPIRED,
    OTP_RATE_LIMITED,
    OTP_LOCKED_OUT,
    ACCOUNT_LINK_REQUIRED,
    AUTH_ERROR,
    EMAIL_PROVIDER_DISABLED,
    NETWORK_ERROR,
    UNKNOWN_ERROR
}

data class MoonHostError(
    val code: MoonHostErrorCode,
    val title: String,
    val description: String,
    val suggestion: String,
    val retryable: Boolean = true
) {
    companion object {
        fun fromCode(code: MoonHostErrorCode, detail: String? = null): MoonHostError = when (code) {
            MoonHostErrorCode.SSH_CONNECTION_FAILED -> MoonHostError(
                code = code,
                title = "SSH Connection Failed",
                description = detail ?: "Could not reach Termux OpenSSH at the configured address and port.",
                suggestion = "Confirm sshd is running inside Termux, verify the host IP and port (default 8022), and check firewall/Wi-Fi settings."
            )
            MoonHostErrorCode.TERMUX_NOT_AVAILABLE -> MoonHostError(
                code = code,
                title = "Termux Unavailable",
                description = detail ?: "Termux was not detected on this device.",
                suggestion = "Install the official Termux release from F-Droid or GitHub Releases, then start OpenSSH."
            )
            MoonHostErrorCode.INVALID_CREDENTIALS -> MoonHostError(
                code = code,
                title = "Invalid Credentials",
                description = detail ?: "Authentication failed with the provided username, password, or SSH key.",
                suggestion = "Run 'whoami' in Termux for your username and reset your password with 'passwd' or check your private key."
            )
            MoonHostErrorCode.HOST_KEY_CHANGED -> MoonHostError(
                code = code,
                title = "SSH Host Key Changed",
                description = detail ?: "The remote host's SSH fingerprint does not match the previously trusted key.",
                suggestion = "This happens if Termux was reinstalled or SSH keys were regenerated, or if the connection is intercepted. Run 'ssh-keygen -lf \$PREFIX/etc/ssh/ssh_host_ed25519_key.pub' in Termux to verify before approving rotation."
            )
            MoonHostErrorCode.HOST_KEY_REJECTED -> MoonHostError(
                code = code,
                title = "Host Key Rejected",
                description = detail ?: "Connection cancelled because the host fingerprint was not trusted.",
                suggestion = "Verify the server fingerprint in Termux and approve it to connect."
            )
            MoonHostErrorCode.INSUFFICIENT_STORAGE -> MoonHostError(
                code = code,
                title = "Insufficient Storage",
                description = detail ?: "Not enough free storage on Termux to complete this operation.",
                suggestion = "Remove old unpinned backups or free space on your device before retrying."
            )
            MoonHostErrorCode.INSUFFICIENT_MEMORY -> MoonHostError(
                code = code,
                title = "Insufficient Memory",
                description = detail ?: "Requested RAM exceeds safe available memory on this device.",
                suggestion = "Lower the allocated heap size (-Xmx) to stay below available device RAM."
            )
            MoonHostErrorCode.JAVA_NOT_FOUND -> MoonHostError(
                code = code,
                title = "Compatible Java Missing",
                description = detail ?: "The required OpenJDK runtime was not found inside Termux.",
                suggestion = "Allow MoonHost to install the matching ARM64 OpenJDK package inside Termux."
            )
            MoonHostErrorCode.SOFTWARE_DOWNLOAD_FAILED -> MoonHostError(
                code = code,
                title = "Software Download Failed",
                description = detail ?: "Could not fetch the selected server software from its official source.",
                suggestion = "Check your internet connection and retry, or select another build version."
            )
            MoonHostErrorCode.SERVER_START_FAILED -> MoonHostError(
                code = code,
                title = "Server Failed to Start",
                description = detail ?: "The supervised Minecraft process exited unexpectedly.",
                suggestion = "Open the Live Console tab to inspect startup logs, Java compatibility, and EULA status."
            )
            MoonHostErrorCode.DUPLICATE_SERVER_RUNNING -> MoonHostError(
                code = code,
                title = "Server Already Running",
                description = detail ?: "An active tmux session or verified PID already owns this server.",
                suggestion = "Reconnect to recover live status instead of starting a duplicate instance."
            )
            MoonHostErrorCode.BACKUP_FAILED -> MoonHostError(
                code = code,
                title = "Backup Failed",
                description = detail ?: "Could not complete and verify the backup archive.",
                suggestion = "World saving (save-on) is automatically restored by the Termux backup trap. Check free storage and retry."
            )
            MoonHostErrorCode.RESTORE_FAILED -> MoonHostError(
                code = code,
                title = "Restore Failed",
                description = detail ?: "Archive validation or file swap failed.",
                suggestion = "Automatic rollback preserves your previous server files intact. Verify the archive before retrying."
            )
            MoonHostErrorCode.ZIP_INVALID -> MoonHostError(
                code = code,
                title = "Invalid Archive",
                description = detail ?: "The selected file is corrupted, not a valid ZIP archive, or contains unsafe paths.",
                suggestion = "Re-export the archive ensuring no HTML page or path-traversal entries ('../') are included."
            )
            MoonHostErrorCode.INCOMPATIBLE_MOD -> MoonHostError(
                code = code,
                title = "Incompatible Mod",
                description = detail ?: "This mod does not match the server's Minecraft version or loader.",
                suggestion = "Select a compatible version for this loader (Fabric, Forge, NeoForge, or Quilt)."
            )
            MoonHostErrorCode.INCOMPATIBLE_PLUGIN_LOADER -> MoonHostError(
                code = code,
                title = "Plugin Not Supported on Mod Loader",
                description = detail ?: "Bukkit/Spigot/Paper plugins cannot run directly on Fabric, Forge, NeoForge, or Quilt.",
                suggestion = "Install plugins only on Paper, Purpur, Spigot, or CraftBukkit servers."
            )
            MoonHostErrorCode.UNSUPPORTED_SOURCE_URL -> MoonHostError(
                code = code,
                title = "Unsupported Source",
                description = detail ?: "This website cannot be automatically resolved without manual authentication or captcha.",
                suggestion = "Use Modrinth, GitHub Releases, GitLab Releases, CurseForge (when configured), or a direct HTTPS JAR link."
            )
            MoonHostErrorCode.UNSAFE_URL_BLOCKED -> MoonHostError(
                code = code,
                title = "Blocked Unsafe Destination",
                description = detail ?: "URL rejected because it uses plaintext HTTP or resolves to a private/loopback/metadata IP.",
                suggestion = "Use a public HTTPS link. For your own LAN archive, use the explicit Local-LAN Direct Import toggle."
            )
            MoonHostErrorCode.DOWNLOAD_SIZE_EXCEEDED -> MoonHostError(
                code = code,
                title = "File Size Limit Exceeded",
                description = detail ?: "Streamed download exceeded the allowed safety limit.",
                suggestion = "Verify the download source and ensure the URL points to the intended archive or JAR."
            )
            MoonHostErrorCode.CHECKSUM_MISMATCH -> MoonHostError(
                code = code,
                title = "Integrity Check Failed",
                description = detail ?: "Downloaded file checksum did not match the publisher's expected hash.",
                suggestion = "Retry the download. Corrupted or tampered artifacts are never installed."
            )
            MoonHostErrorCode.PERMISSION_DENIED -> MoonHostError(
                code = code,
                title = "Permission Denied",
                description = detail ?: "You do not have permission to perform this action.",
                suggestion = "Ensure you are signed in with a verified Google or Email OTP account."
            )
            MoonHostErrorCode.STALE_FENCING_TOKEN -> MoonHostError(
                code = code,
                title = "Operation Lease Expired",
                description = detail ?: "Another device acquired a newer lock token for this server.",
                suggestion = "Refresh server status and retry once the other device finishes."
            )
            MoonHostErrorCode.DEVICE_LOCK_BUSY -> MoonHostError(
                code = code,
                title = "Server Busy on Another Device",
                description = detail ?: "Another signed-in device currently holds an active operation lock.",
                suggestion = "Wait for the ongoing operation to complete before starting a conflicting task."
            )
            MoonHostErrorCode.UNSUPPORTED_EMAIL_DOMAIN -> MoonHostError(
                code = code,
                title = "Gmail Required",
                description = detail ?: "Only @gmail.com email addresses are accepted by MoonHost.",
                suggestion = "Enter a valid Gmail address ending in @gmail.com.",
                retryable = false
            )
            MoonHostErrorCode.OTP_BACKEND_NOT_CONFIGURED -> MoonHostError(
                code = code,
                title = "Email OTP Backend Not Configured",
                description = detail ?: "Real email delivery requires deploying the external MoonHost Auth/OTP Cloud Functions backend and setting OTP_BACKEND_URL.",
                suggestion = "Use Continue with Google right now (bypasses OTP), or configure OTP_BACKEND_URL in the Secrets panel after deploying the backend.",
                retryable = false
            )
            MoonHostErrorCode.OTP_INVALID -> MoonHostError(
                code = code,
                title = "Incorrect Code",
                description = detail ?: "The 6-digit verification code did not match.",
                suggestion = "Check your Gmail inbox and try again."
            )
            MoonHostErrorCode.OTP_EXPIRED -> MoonHostError(
                code = code,
                title = "Code Expired",
                description = detail ?: "Verification codes expire after 5 minutes.",
                suggestion = "Tap Resend OTP to request a new single-use code."
            )
            MoonHostErrorCode.OTP_RATE_LIMITED -> MoonHostError(
                code = code,
                title = "Too Many Requests",
                description = detail ?: "Please wait for the cooldown before requesting another code.",
                suggestion = "Wait until the 60-second timer finishes."
            )
            MoonHostErrorCode.OTP_LOCKED_OUT -> MoonHostError(
                code = code,
                title = "Verification Locked",
                description = detail ?: "Maximum 5 incorrect attempts reached for this OTP.",
                suggestion = "Request a new code after the cooldown period."
            )
            MoonHostErrorCode.ACCOUNT_LINK_REQUIRED -> MoonHostError(
                code = code,
                title = "Account Already Exists",
                description = detail ?: "This Gmail address is already registered with another sign-in method.",
                suggestion = "Verify ownership of your existing sign-in method before linking accounts."
            )
            MoonHostErrorCode.AUTH_ERROR -> MoonHostError(
                code = code,
                title = "Authentication Failed",
                description = detail ?: "Could not complete sign-in or registration.",
                suggestion = "Check your Gmail address and password, or continue with Google Sign-In."
            )
            MoonHostErrorCode.EMAIL_PROVIDER_DISABLED -> MoonHostError(
                code = code,
                title = "Email Sign-In Disabled",
                description = detail ?: "Email/Password sign-in is currently turned off in Firebase Authentication.",
                suggestion = "Use Continue with Google right now, or enable Email/Password in Firebase Console > Authentication > Sign-in method.",
                retryable = false
            )
            MoonHostErrorCode.NETWORK_ERROR -> MoonHostError(
                code = code,
                title = "Network Unavailable",
                description = detail ?: "Could not connect to the remote service.",
                suggestion = "Check your Wi-Fi or mobile data connection and try again."
            )
            MoonHostErrorCode.UNKNOWN_ERROR -> MoonHostError(
                code = code,
                title = "Unexpected Error",
                description = detail ?: "An unexpected error occurred.",
                suggestion = "Retry the action or check connection diagnostics."
            )
        }
    }
}
