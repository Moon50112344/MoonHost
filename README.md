# MoonHost — Android (Kotlin + Jetpack Compose)

Self-hosted Minecraft server manager for Android, built by **Moon Studio**, powered by **Termux SSH/SFTP**, **Firebase Auth & Cloud Firestore**, and an Apple-inspired **Lunar Blue** Material 3 UI.

## What Works Live Out of the Box
- **Google Sign-In + Cloud Firestore** (verified `@gmail.com` accounts, bypasses OTP, syncs profile, devices, server metadata, backup metadata, and distributed operation leases).
- **4-Step Onboarding & Termux SSH/SFTP** (Ed25519/ECDSA/RSA SHA-2 host-key Trust-On-First-Use verification, Keystore-encrypted credentials, detached `tmux` + `flock` supervisor with `/proc/<pid>/stat` PID-reuse protection).
- **Independent Termux Backup, Scheduler & Safe Restore** (`moonhost_backup.sh` with POSIX `EXIT/INT/TERM/HUP` trap guaranteeing `save-on`, `moonhost_scheduler.sh` for missed-job catch-up, `moonhost_restore.sh` protecting internal state/lock/token files with automatic rollback).
- **Live Software Catalog & Mod/Plugin Resolver** (PaperMC **Fill v3 API**, Purpur v2, Mojang Vanilla manifest, Fabric v2, Quilt v3, NeoForge Maven XML, Forge promotions JSON, Spigot/CraftBukkit BuildTools workflow, Modrinth v2, GitHub Releases, GitLab Releases v4, direct HTTPS JAR/ZIP).
- **Hardened Import & Download Security** (DNS-pinned `OkHttp`, redirect re-validation, IPv4-mapped IPv6 / CGNAT / private IP blocking, streamed byte caps, ZIP-Slip guards, GitHub blob-to-raw conversion, non-fatal missing-file detection).
- **Real Minecraft Server List Ping (SLP)** (VarInt handshake + status JSON + ping/pong RTT, separated from SSH reachability, plus CGNAT/LAN/Public classification).
- **Worldwide Localization** (13 built-in languages including RTL Arabic layout and searchable native-name picker with English fallback).

## Optional External Configuration (AI Studio Secrets Panel)
Declare these in the **Secrets panel** only when you deploy the corresponding external service:
- `OTP_BACKEND_URL` — HTTPS base URL of your deployed **Cloud Functions Gen 2** Email/Password + 6-digit OTP backend. When unset, MoonHost honestly displays `OTP_BACKEND_NOT_CONFIGURED` (never fakes OTPs or displays hardcoded codes).
- `MOD_PROXY_URL` — Recommended HTTPS backend proxy for **CurseForge API v1** (`gameId=432`).
- `CURSEFORGE_API_KEY` — Optional direct CurseForge API key (proxy recommended for production).

## Required Email/Password + OTP Backend Contract
If enabling Gmail-only Email/Password + OTP authentication, deploy an HTTPS backend implementing:
1. `POST /auth/register` — `{ email, password }` → creates pending account, emails hashed single-use 6-digit OTP (5-min expiry, 60s resend cooldown, 5 max attempts), returns `{ challengeId, expiresAtMs, resendAvailableAtMs, remainingAttempts }`.
2. `POST /auth/login` — `{ email, password }` → verifies password, sends fresh OTP challenge.
3. `POST /auth/otp/verify` — `{ challengeId, otp, purpose }` → atomically verifies hash, marks consumed, returns `{ customToken, linkedExistingAccount }` (never logs plaintext OTPs).
4. `POST /auth/otp/resend` — enforces 60s cooldown & rate limits.
5. `POST /auth/password/forgot` — sends password reset email with non-enumerating response.

## Termux Quick Setup
Inside official Termux (F-Droid / GitHub Releases):
```sh
pkg update && pkg upgrade -y
pkg install openssh tmux util-linux curl tar gzip -y
passwd
whoami
sshd
termux-wake-lock
```
Check host key fingerprint anytime with:
```sh
ssh-keygen -lf $PREFIX/etc/ssh/ssh_host_ed25519_key.pub
```

## Verification Matrix
- **Automated JVM Unit Tests** (`./gradlew :app:testDebugUnitTest`): Gmail validation, OTP expiry/cooldown/lockout/unconfigured error, URL/DNS/IPv4-mapped IPv6/byte-cap guards, GitHub blob-to-raw, ZIP analyzer & ZIP-Slip defense, Minecraft SLP framing/parsing & non-MC port detection, software/Java compatibility, network classifier, 13-language localization & RTL, Termux trap/restore exclusions.
- **Physical Device / External Testing Needed**: Live Termux OpenSSH hosting on ARM64 Android, Android 15 Doze/6-hour FGS behavior, live deployed Cloud Functions Email/OTP delivery, optional CurseForge API proxy.
