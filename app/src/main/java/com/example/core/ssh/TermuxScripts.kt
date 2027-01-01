package com.example.core.ssh

/**
 * Authoritative POSIX Termux scripts deployed idempotently into ~/MoonHost/scripts/.
 * - Uses tmux + flock + /proc/<pid>/stat field-22 start time for PID-reuse-safe supervision.
 * - Independent moonhost_backup.sh with POSIX EXIT/INT/TERM/HUP trap guaranteeing save-on restoration.
 * - Persistent moonhost_scheduler.sh for Termux-side scheduling and missed-job catch-up.
 * - Protected internal metadata guards during backup restore with verified swap & rollback.
 */
object TermuxScripts {
    const val BASE_DIR = "\$HOME/MoonHost"
    const val SUPERVISOR_REVISION = 2
    val REQUIRED_SUBDIRS = listOf(
        "servers", "backups", "downloads", "uploads", "logs",
        "cache", "runtimes", "software", "scripts", "config", "temp"
    )

    val SETUP_COMMANDS: List<Pair<String, String>> = listOf(
        "1. Update Termux packages" to "pkg update && pkg upgrade -y",
        "2. Install minimal prerequisites (OpenSSH, tmux, flock, curl)" to "pkg install openssh tmux util-linux curl tar gzip -y",
        "3. Set your Termux SSH password" to "passwd",
        "4. Check your SSH username" to "whoami",
        "5. Check your device IP (Wi-Fi / LAN)" to "ip addr | grep 'inet '",
        "6. View SSH host key fingerprint (for verification)" to "ssh-keygen -lf \$PREFIX/etc/ssh/ssh_host_ed25519_key.pub",
        "7. Start OpenSSH daemon (default port 8022)" to "sshd",
        "8. Optional: Keep Termux awake during hosting" to "termux-wake-lock"
    )

    fun bootstrapScript(): String = """
        #!/data/data/com.termux/files/usr/bin/sh
        set -eu
        BASE="${'$'}HOME/MoonHost"
        mkdir -p "${'$'}BASE/servers" "${'$'}BASE/backups" "${'$'}BASE/downloads" "${'$'}BASE/uploads" \
                 "${'$'}BASE/logs" "${'$'}BASE/cache" "${'$'}BASE/runtimes" "${'$'}BASE/software" \
                 "${'$'}BASE/scripts" "${'$'}BASE/config" "${'$'}BASE/temp"
        chmod 700 "${'$'}BASE" "${'$'}BASE/config" "${'$'}BASE/scripts"
        [ -f "${'$'}BASE/config/backup_schedules.json" ] || printf '[]\n' > "${'$'}BASE/config/backup_schedules.json"
        echo "MOONHOST_BOOTSTRAP_OK"
    """.trimIndent()

    /**
     * Supervisor script deployed to ~/MoonHost/scripts/moonhost_supervisor.sh.
     * Supports: start, stop, status, send, reconcile, emergency-stop-all.
     * Never executes broad kills; validates BOTH tmux session AND /proc/<pid>/stat start time.
     */
    val SUPERVISOR_SCRIPT: String = """
        #!/data/data/com.termux/files/usr/bin/sh
        # MOONHOST_SUPERVISOR_REV=$SUPERVISOR_REVISION
        set -eu
        BASE="${'$'}HOME/MoonHost"
        CMD="${'$'}{1:-reconcile}"
        SRV_ID="${'$'}{2:-}"
        TOKEN="${'$'}{3:-0}"
        ARG4="${'$'}{4:-}"
        ARG5="${'$'}{5:-}"

        get_proc_start() {
          PID="${'$'}1"
          [ -r "/proc/${'$'}PID/stat" ] || { echo ""; return; }
          awk '{print ${'$'}22}' "/proc/${'$'}PID/stat" 2>/dev/null || echo ""
        }

        check_fencing() {
          DIR="${'$'}1"
          IN_TOK="${'$'}2"
          TOK_FILE="${'$'}DIR/.fencing_token"
          CUR=0
          [ -f "${'$'}TOK_FILE" ] && CUR=$(cat "${'$'}TOK_FILE" 2>/dev/null || echo 0)
          if [ "${'$'}IN_TOK" -gt 0 ] && [ "${'$'}IN_TOK" -lt "${'$'}CUR" ]; then
            echo "STALE_FENCING_TOKEN"
            exit 42
          fi
          if [ "${'$'}IN_TOK" -ge "${'$'}CUR" ]; then
            printf '%s' "${'$'}IN_TOK" > "${'$'}TOK_FILE"
          fi
        }

        is_verified_alive() {
          DIR="${'$'}1"
          SESS="mh_${'$'}2"
          [ -f "${'$'}DIR/.moonhost_run.json" ] || {
            tmux has-session -t "${'$'}SESS" 2>/dev/null && return 0 || return 1
          }
          PID=$(grep -o '"pid":[0-9]*' "${'$'}DIR/.moonhost_run.json" | head -n1 | cut -d: -f2 || echo "")
          START=$(grep -o '"procStartTime":"[^"]*"' "${'$'}DIR/.moonhost_run.json" | head -n1 | cut -d'"' -f4 || echo "")
          if [ -n "${'$'}PID" ] && [ -d "/proc/${'$'}PID" ]; then
            CUR_START=$(get_proc_start "${'$'}PID")
            if [ -n "${'$'}START" ] && [ "${'$'}CUR_START" = "${'$'}START" ]; then
              return 0
            fi
          fi
          return 1
        }

        case "${'$'}CMD" in
          start)
            DIR="${'$'}BASE/servers/${'$'}SRV_ID"
            [ -d "${'$'}DIR" ] || { echo "SERVER_DIR_MISSING"; exit 2; }
            exec 9>"${'$'}DIR/.mh_op.lock"
            flock -w 10 9 || { echo "LOCK_BUSY"; exit 3; }
            check_fencing "${'$'}DIR" "${'$'}TOKEN"
            if is_verified_alive "${'$'}DIR" "${'$'}SRV_ID" || tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 9>&-; then
              echo "DUPLICATE_SERVER_RUNNING"
              exit 4
            fi
            # Refuse start if an interrupted restore awaits recovery
            if [ -f "${'$'}DIR/.restore_state.json" ] && grep -qE '"phase":"(swapping|verifying|rolling_back)"' "${'$'}DIR/.restore_state.json"; then
              echo "INTERRUPTED_RESTORE_PENDING"
              exit 5
            fi
            RAM_MB="${'$'}{ARG4:-2048}"
            JAR="${'$'}{ARG5:-server.jar}"
            cd "${'$'}DIR"
            # Double-close fd 9 so detached tmux server daemon & JVM never inherit the flock!
            (exec 9>&-; tmux new-session -d -s "mh_${'$'}SRV_ID" "exec 9>&-; java -Xms512M -Xmx${'$'}{RAM_MB}M -jar '${'$'}JAR' nogui" 9>&-)
            sleep 1
            PANE_PID=$(tmux list-panes -t "mh_${'$'}SRV_ID" -F '#{pane_pid}' 2>/dev/null 9>&- | head -n1 || echo "")
            PROC_START=$(get_proc_start "${'$'}PANE_PID")
            printf '{"serverId":"%s","tmuxSession":"mh_%s","pid":%s,"procStartTime":"%s","startedAt":%s}\n' \
              "${'$'}SRV_ID" "${'$'}SRV_ID" "${'$'}{PANE_PID:-0}" "${'$'}{PROC_START:-}" "$(date +%s)" > "${'$'}DIR/.moonhost_run.json"
            echo "STARTED:${'$'}{PANE_PID:-0}"
            ;;
          stop)
            DIR="${'$'}BASE/servers/${'$'}SRV_ID"
            [ -d "${'$'}DIR" ] || { echo "STOPPED"; exit 0; }
            exec 9>"${'$'}DIR/.mh_op.lock"
            flock -w 10 9 || { echo "LOCK_BUSY"; exit 3; }
            check_fencing "${'$'}DIR" "${'$'}TOKEN"
            if tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 9>&-; then
              tmux send-keys -t "mh_${'$'}SRV_ID" -l -- "stop" 9>&-
              tmux send-keys -t "mh_${'$'}SRV_ID" Enter 9>&-
              i=0
              while [ "${'$'}i" -lt 20 ] && tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 9>&-; do
                sleep 1
                i=$((i + 1))
              done
            fi
            if is_verified_alive "${'$'}DIR" "${'$'}SRV_ID"; then
              PID=$(grep -o '"pid":[0-9]*' "${'$'}DIR/.moonhost_run.json" | head -n1 | cut -d: -f2 || echo "")
              [ -n "${'$'}PID" ] && [ "${'$'}PID" -gt 1 ] && kill -TERM "${'$'}PID" 2>/dev/null || true
              sleep 3
              is_verified_alive "${'$'}DIR" "${'$'}SRV_ID" && [ "${'$'}PID" -gt 1 ] && kill -KILL "${'$'}PID" 2>/dev/null || true
            fi
            rm -f "${'$'}DIR/.moonhost_run.json"
            echo "STOPPED"
            ;;
          send)
            tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null || { echo "NOT_RUNNING"; exit 6; }
            tmux send-keys -t "mh_${'$'}SRV_ID" -l -- "${'$'}TOKEN"
            tmux send-keys -t "mh_${'$'}SRV_ID" Enter
            echo "SENT"
            ;;
          reconcile)
            for D in "${'$'}BASE/servers/"*; do
              [ -d "${'$'}D" ] || continue
              ID=$(basename "${'$'}D")
              STATE="STOPPED"
              if is_verified_alive "${'$'}D" "${'$'}ID"; then
                STATE="RUNNING"
              fi
              SAVEOFF="0"
              if [ -f "${'$'}D/.backup_state.json" ] && grep -q '"phase":"save_off_active"' "${'$'}D/.backup_state.json"; then
                BPID=$(grep -o '"pid":[0-9]*' "${'$'}D/.backup_state.json" | head -n1 | cut -d: -f2 || echo "")
                if [ -z "${'$'}BPID" ] || [ ! -d "/proc/${'$'}BPID" ]; then
                  SAVEOFF="1"
                  if [ "${'$'}STATE" = "RUNNING" ]; then
                    tmux send-keys -t "mh_${'$'}ID" -l -- "save-on"
                    tmux send-keys -t "mh_${'$'}ID" Enter
                    tmux send-keys -t "mh_${'$'}ID" -l -- "save-all flush"
                    tmux send-keys -t "mh_${'$'}ID" Enter
                  fi
                  printf '{"phase":"save_on_restored","recoveredAt":%s}\n' "$(date +%s)" > "${'$'}D/.backup_state.json"
                fi
              fi
              RESTORE_PENDING="0"
              if [ -f "${'$'}D/.restore_state.json" ] && grep -qE '"phase":"(swapping|verifying|rolling_back)"' "${'$'}D/.restore_state.json"; then
                RESTORE_PENDING="1"
              fi
              echo "SRV|${'$'}ID|${'$'}STATE|${'$'}SAVEOFF|${'$'}RESTORE_PENDING"
            done
            ;;
          delete)
            case "${'$'}SRV_ID" in
              ""|*.*|*/*|*[!a-zA-Z0-9_-]*)
                echo "INVALID_SERVER_ID"
                exit 9
                ;;
            esac
            DIR="${'$'}BASE/servers/${'$'}SRV_ID"
            if [ ! -d "${'$'}DIR" ]; then
              echo "DELETED"
              exit 0
            fi
            exec 9>"${'$'}DIR/.mh_op.lock"
            flock -w 10 9 || { echo "LOCK_BUSY"; exit 3; }
            check_fencing "${'$'}DIR" "${'$'}TOKEN"
            if tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 9>&-; then
              tmux send-keys -t "mh_${'$'}SRV_ID" -l -- "stop" 9>&-
              tmux send-keys -t "mh_${'$'}SRV_ID" Enter 9>&-
              i=0
              while [ "${'$'}i" -lt 15 ] && tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 9>&-; do
                sleep 1
                i=$((i + 1))
              done
            fi
            if is_verified_alive "${'$'}DIR" "${'$'}SRV_ID"; then
              PID=$(grep -o '"pid":[0-9]*' "${'$'}DIR/.moonhost_run.json" | head -n1 | cut -d: -f2 || echo "")
              [ -n "${'$'}PID" ] && [ "${'$'}PID" -gt 1 ] && kill -TERM "${'$'}PID" 2>/dev/null || true
              sleep 2
              is_verified_alive "${'$'}DIR" "${'$'}SRV_ID" && [ "${'$'}PID" -gt 1 ] && kill -KILL "${'$'}PID" 2>/dev/null || true
            fi
            exec 9>&-
            rm -rf "${'$'}DIR"
            echo "DELETED"
            ;;
          emergency-stop-all)
            for D in "${'$'}BASE/servers/"*; do
              [ -d "${'$'}D" ] || continue
              ID=$(basename "${'$'}D")
              "${'$'}0" stop "${'$'}ID" 0 >/dev/null 2>&1 || true
            done
            echo "ALL_MANAGED_STOPPED"
            ;;
        esac
    """.trimIndent()

    /**
     * Independent detached backup coordinator with guaranteed POSIX trap restoring save-on
     * even on SSH drop, error, or termination signal.
     */
    val BACKUP_SCRIPT: String = """
        #!/data/data/com.termux/files/usr/bin/sh
        set -eu
        BASE="${'$'}HOME/MoonHost"
        SRV_ID="${'$'}1"
        TOKEN="${'$'}{2:-0}"
        ARCHIVE_NAME="${'$'}{3:-backup_$(date +%Y%m%d_%H%M%S).tar.gz}"
        DIR="${'$'}BASE/servers/${'$'}SRV_ID"
        BKP_DIR="${'$'}BASE/backups/${'$'}SRV_ID"
        mkdir -p "${'$'}BKP_DIR"
        exec 8>"${'$'}DIR/.backup.lock"
        flock -w 10 8 || { echo "BACKUP_ALREADY_RUNNING"; exit 3; }

        SAVE_OFF_SET=0
        STATE_FILE="${'$'}DIR/.backup_state.json"
        PART_FILE="${'$'}BKP_DIR/${'$'}ARCHIVE_NAME.part"
        FINAL_FILE="${'$'}BKP_DIR/${'$'}ARCHIVE_NAME"
        START_TIME=$(awk '{print ${'$'}22}' "/proc/${'$'}${'$'}/stat" 2>/dev/null || echo "")

        cleanup() {
          if [ "${'$'}SAVE_OFF_SET" = "1" ] && tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 8>&-; then
            tmux send-keys -t "mh_${'$'}SRV_ID" -l -- "save-on" 8>&-
            tmux send-keys -t "mh_${'$'}SRV_ID" Enter 8>&-
            printf '{"phase":"save_on_restored","pid":%s,"procStartTime":"%s","updatedAt":%s}\n' "${'$'}${'$'}" "${'$'}START_TIME" "$(date +%s)" > "${'$'}STATE_FILE"
          fi
        }
        trap cleanup EXIT INT TERM HUP

        if tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 8>&-; then
          printf '{"phase":"save_off_active","fencingToken":%s,"pid":%s,"procStartTime":"%s","startedAt":%s}\n' "${'$'}TOKEN" "${'$'}${'$'}" "${'$'}START_TIME" "$(date +%s)" > "${'$'}STATE_FILE"
          tmux send-keys -t "mh_${'$'}SRV_ID" -l -- "save-off" 8>&-
          tmux send-keys -t "mh_${'$'}SRV_ID" Enter 8>&-
          SAVE_OFF_SET=1
          tmux send-keys -t "mh_${'$'}SRV_ID" -l -- "save-all flush" 8>&-
          tmux send-keys -t "mh_${'$'}SRV_ID" Enter 8>&-
          sleep 3
        fi

        printf '{"phase":"archiving","fencingToken":%s,"pid":%s,"procStartTime":"%s","startedAt":%s}\n' "${'$'}TOKEN" "${'$'}${'$'}" "${'$'}START_TIME" "$(date +%s)" > "${'$'}STATE_FILE"
        tar -czf "${'$'}PART_FILE" \
          --exclude='session.lock' \
          --exclude='.lock' \
          --exclude='.mh_op.lock' \
          --exclude='.backup.lock' \
          --exclude='.moonhost_run.json' \
          --exclude='.backup_state.json' \
          --exclude='.restore_state.json' \
          --exclude='.fencing_token' \
          -C "${'$'}DIR" .

        printf '{"phase":"verifying","fencingToken":%s,"pid":%s,"procStartTime":"%s","startedAt":%s}\n' "${'$'}TOKEN" "${'$'}${'$'}" "${'$'}START_TIME" "$(date +%s)" > "${'$'}STATE_FILE"
        gzip -t "${'$'}PART_FILE"
        tar -tzf "${'$'}PART_FILE" >/dev/null
        SHA=$(sha256sum "${'$'}PART_FILE" | awk '{print ${'$'}1}')
        SIZE=$(wc -c < "${'$'}PART_FILE" | tr -d ' ')
        mv "${'$'}PART_FILE" "${'$'}FINAL_FILE"
        printf '%s  %s\n' "${'$'}SHA" "${'$'}ARCHIVE_NAME" > "${'$'}FINAL_FILE.sha256"
        echo "BACKUP_OK|${'$'}ARCHIVE_NAME|${'$'}SIZE|${'$'}SHA"
    """.trimIndent()

    /**
     * Persistent Termux-side scheduler script checking ~/MoonHost/config/backup_schedules.json
     * for due or missed backup jobs after device restarts, honoring retention limits and free disk.
     */
    val SCHEDULER_SCRIPT: String = """
        #!/data/data/com.termux/files/usr/bin/sh
        set -eu
        BASE="${'$'}HOME/MoonHost"
        SCHED_FILE="${'$'}BASE/config/backup_schedules.json"
        RUN_ONCE="${'$'}{1:-once}"
        mkdir -p "${'$'}BASE/config" "${'$'}BASE/logs"
        [ -f "${'$'}SCHED_FILE" ] || { printf '[]\n' > "${'$'}SCHED_FILE"; }

        run_due() {
          NOW=$(date +%s)
          FREE_MB=$(df -m "${'$'}HOME" 2>/dev/null | tail -n1 | awk '{print ${'$'}4}' || echo 0)
          [ "${'$'}FREE_MB" -ge 512 ] || { echo "LOW_DISK_SKIP:${'$'}FREE_MB"; return 0; }
          # Format per line in backup_schedules.tsv: serverId<TAB>intervalSec<TAB>keepCount<TAB>lastRunEpoch
          TSV="${'$'}BASE/config/backup_schedules.tsv"
          [ -f "${'$'}TSV" ] || return 0
          TMP="${'$'}TSV.tmp"
          : > "${'$'}TMP"
          while IFS=$(printf '\t') read -r SRV_ID INTERVAL KEEP LAST_RUN || [ -n "${'$'}{SRV_ID:-}" ]; do
            [ -n "${'$'}{SRV_ID:-}" ] || continue
            INTERVAL="${'$'}{INTERVAL:-0}"
            KEEP="${'$'}{KEEP:-5}"
            LAST_RUN="${'$'}{LAST_RUN:-0}"
            if [ "${'$'}INTERVAL" -gt 0 ] && [ $((NOW - LAST_RUN)) -ge "${'$'}INTERVAL" ]; then
              ARC="sched_${'$'}SRV_ID_$(date +%Y%m%d_%H%M%S).tar.gz"
              if sh "${'$'}BASE/scripts/moonhost_backup.sh" "${'$'}SRV_ID" 0 "${'$'}ARC" >> "${'$'}BASE/logs/scheduler.log" 2>&1; then
                LAST_RUN="${'$'}NOW"
                # Enforce retention while preserving pinned backups listed in .pinned_backups
                BKP_DIR="${'$'}BASE/backups/${'$'}SRV_ID"
                COUNT=0
                for F in $(ls -1t "${'$'}BKP_DIR"/*.tar.gz 2>/dev/null || true); do
                  BN=$(basename "${'$'}F")
                  if [ -f "${'$'}BKP_DIR/.pinned_backups" ] && grep -qxF "${'$'}BN" "${'$'}BKP_DIR/.pinned_backups"; then
                    continue
                  fi
                  COUNT=$((COUNT + 1))
                  if [ "${'$'}COUNT" -gt "${'$'}KEEP" ]; then
                    rm -f "${'$'}F" "${'$'}F.sha256"
                  fi
                done
              fi
            fi
            printf '%s\t%s\t%s\t%s\n' "${'$'}SRV_ID" "${'$'}INTERVAL" "${'$'}KEEP" "${'$'}LAST_RUN" >> "${'$'}TMP"
          done < "${'$'}TSV"
          mv "${'$'}TMP" "${'$'}TSV"
          echo "SCHEDULER_TICK_OK"
        }

        if [ "${'$'}RUN_ONCE" = "daemon" ]; then
          while true; do
            run_due || true
            sleep 300
          done
        else
          run_due
        fi
    """.trimIndent()

    /**
     * Safe backup restore script:
     * - Protects internal MoonHost lock/state/token files from overwrite.
     * - Writes .restore_state.json phases for interrupted restore detection.
     * - Verifies archive integrity, stages extraction, preserves rollback snapshot, and swaps safely.
     */
    val RESTORE_SCRIPT: String = """
        #!/data/data/com.termux/files/usr/bin/sh
        set -eu
        BASE="${'$'}HOME/MoonHost"
        SRV_ID="${'$'}1"
        ARCHIVE_NAME="${'$'}2"
        TOKEN="${'$'}{3:-0}"
        DIR="${'$'}BASE/servers/${'$'}SRV_ID"
        BKP_FILE="${'$'}BASE/backups/${'$'}SRV_ID/${'$'}ARCHIVE_NAME"
        STAGE="${'$'}BASE/temp/restore_stage_${'$'}SRV_ID"
        ROLLBACK="${'$'}BASE/temp/restore_rollback_${'$'}SRV_ID"
        STATE_FILE="${'$'}DIR/.restore_state.json"

        [ -f "${'$'}BKP_FILE" ] || { echo "BACKUP_MISSING"; exit 2; }
        mkdir -p "${'$'}DIR" "${'$'}BASE/temp"
        exec 9>"${'$'}DIR/.mh_op.lock"
        flock -w 10 9 || { echo "LOCK_BUSY"; exit 3; }

        if tmux has-session -t "mh_${'$'}SRV_ID" 2>/dev/null 9>&-; then
          echo "SERVER_MUST_BE_STOPPED"
          exit 4
        fi

        # Verify checksum if sidecar exists
        if [ -f "${'$'}BKP_FILE.sha256" ]; then
          EXPECTED=$(awk '{print ${'$'}1}' "${'$'}BKP_FILE.sha256")
          ACTUAL=$(sha256sum "${'$'}BKP_FILE" | awk '{print ${'$'}1}')
          [ "${'$'}EXPECTED" = "${'$'}ACTUAL" ] || { echo "CHECKSUM_MISMATCH"; exit 5; }
        fi

        gzip -t "${'$'}BKP_FILE"
        rm -rf "${'$'}STAGE" "${'$'}ROLLBACK"
        mkdir -p "${'$'}STAGE" "${'$'}ROLLBACK"

        # Reject path traversal or absolute paths in tar listing before extraction
        if tar -tzf "${'$'}BKP_FILE" | grep -qE '(^/|\.\./|^\.\.$)'; then
          rm -rf "${'$'}STAGE" "${'$'}ROLLBACK"
          echo "UNSAFE_ARCHIVE_PATHS"
          exit 6
        fi

        printf '{"phase":"swapping","archive":"%s","fencingToken":%s,"updatedAt":%s}\n' "${'$'}ARCHIVE_NAME" "${'$'}TOKEN" "$(date +%s)" > "${'$'}STATE_FILE"

        tar -xzf "${'$'}BKP_FILE" -C "${'$'}STAGE" \
          --exclude='.lock' \
          --exclude='.mh_op.lock' \
          --exclude='.backup.lock' \
          --exclude='.moonhost_run.json' \
          --exclude='.backup_state.json' \
          --exclude='.restore_state.json' \
          --exclude='.fencing_token' \
          --exclude='session.lock'

        # Snapshot current non-protected files into rollback directory
        cp -a "${'$'}DIR/." "${'$'}ROLLBACK/" 2>/dev/null || true

        rollback_now() {
          printf '{"phase":"rolling_back","archive":"%s","updatedAt":%s}\n' "${'$'}ARCHIVE_NAME" "$(date +%s)" > "${'$'}STATE_FILE"
          for E in "${'$'}ROLLBACK"/* "${'$'}ROLLBACK"/.[!.]*; do
            [ -e "${'$'}E" ] || continue
            BN=$(basename "${'$'}E")
            case "${'$'}BN" in
              .lock|.mh_op.lock|.backup.lock|.moonhost_run.json|.backup_state.json|.restore_state.json|.fencing_token) continue ;;
            esac
            rm -rf "${'$'}DIR/${'$'}BN"
            mv "${'$'}E" "${'$'}DIR/${'$'}BN"
          done
          printf '{"phase":"rolled_back","archive":"%s","updatedAt":%s}\n' "${'$'}ARCHIVE_NAME" "$(date +%s)" > "${'$'}STATE_FILE"
        }

        # Clear existing non-protected entries before swap
        for E in "${'$'}DIR"/* "${'$'}DIR"/.[!.]*; do
          [ -e "${'$'}E" ] || continue
          BN=$(basename "${'$'}E")
          case "${'$'}BN" in
            .lock|.mh_op.lock|.backup.lock|.moonhost_run.json|.backup_state.json|.restore_state.json|.fencing_token) continue ;;
          esac
          rm -rf "${'$'}E"
        done

        # Move staged entries in
        for E in "${'$'}STAGE"/* "${'$'}STAGE"/.[!.]*; do
          [ -e "${'$'}E" ] || continue
          BN=$(basename "${'$'}E")
          case "${'$'}BN" in
            .lock|.mh_op.lock|.backup.lock|.moonhost_run.json|.backup_state.json|.restore_state.json|.fencing_token) continue ;;
          esac
          if ! mv "${'$'}E" "${'$'}DIR/${'$'}BN"; then
            rollback_now
            echo "RESTORE_FAILED_ROLLED_BACK"
            exit 7
          fi
        done

        printf '{"phase":"verifying","archive":"%s","updatedAt":%s}\n' "${'$'}ARCHIVE_NAME" "$(date +%s)" > "${'$'}STATE_FILE"
        if [ ! -f "${'$'}DIR/server.properties" ] && [ ! -d "${'$'}DIR/world" ]; then
          rollback_now
          echo "RESTORE_STRUCTURAL_CHECK_FAILED"
          exit 8
        fi

        rm -rf "${'$'}STAGE" "${'$'}ROLLBACK"
        printf '{"phase":"complete","archive":"%s","updatedAt":%s}\n' "${'$'}ARCHIVE_NAME" "$(date +%s)" > "${'$'}STATE_FILE"
        echo "RESTORE_OK|${'$'}ARCHIVE_NAME"
    """.trimIndent()
}
