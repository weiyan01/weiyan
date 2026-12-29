#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: bash scripts/microsegmentation-timer.sh <start|stop|status|once> [options]
  start            Load a macOS launchd job: run now, then every 60 seconds
  stop             Unload this workspace's timer
  status           Show launchd state, arguments and last exit code
  once             Send one batch without loading a timer
  --count N        Maximum records per batch (default: 24)
  --base-url URL   Gateway URL (default: http://127.0.0.1:8080)
  --dry-run        Preview start's plist or once's JSON without sending/loading
  --help           Show usage
Only use against test environments. No login auto-start is installed.
EOF
}

action=${1:-}
if [[ "$action" == --help ]]; then usage; exit 0; fi
case "$action" in
    start|stop|status|once) shift ;;
    *) usage >&2; exit 2 ;;
esac
count=24
base_url=http://127.0.0.1:8080
dry_run=false
while (($#)); do
    case "$1" in
        --help) usage; exit 0 ;;
        --dry-run) dry_run=true; shift ;;
        --count|--base-url)
            if (($# < 2)); then echo "Missing value for $1" >&2; exit 2; fi
            case "$1" in
                --count) count=$2 ;;
                --base-url) base_url=$2 ;;
            esac
            shift 2 ;;
        *) echo "Unknown option: $1" >&2; exit 2 ;;
    esac
done
if [[ ! "$count" =~ ^[1-9][0-9]{0,5}$ ]]; then
    echo "count must be an integer from 1 to 999999" >&2
    exit 2
fi
if [[ ! "$base_url" =~ ^https?://[^[:space:]]+$ ]]; then
    echo "base-url must be an HTTP(S) URL without whitespace" >&2
    exit 2
fi
if "$dry_run" && [[ "$action" == stop || "$action" == status ]]; then
    echo "dry-run is only supported for start and once" >&2
    exit 2
fi

project_dir=$(cd "$(dirname "$0")/.." && pwd -P)
simulator="$project_dir/scripts/simulate-alerts.sh"
if [[ "$action" == once ]]; then
    options=(--base-url "$base_url" --category microsegmentation --count "$count"
        --interval 0 --duration 50 --timeout 5)
    if "$dry_run"; then options+=(--dry-run); fi
    exec /bin/bash "$simulator" "${options[@]}"
fi

if [[ "$(uname -s)" != Darwin ]]; then
    echo "Timer start/stop/status requires macOS launchd; use once on other systems" >&2
    exit 2
fi
workspace_id=$(printf '%s' "$project_dir" | cksum | awk '{print $1}')
label="com.agentstudy.microsegmentation.$workspace_id"
target="gui/$(id -u)/$label"
runtime_dir="$project_dir/.runtime"
plist="$runtime_dir/microsegmentation-timer.plist"
log="$runtime_dir/microsegmentation-timer.log"

xml() {
    printf '%s' "$1" | sed -e 's/&/\&amp;/g' -e 's/</\&lt;/g' -e 's/>/\&gt;/g'
}

configuration() {
    cat <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>$label</string>
  <key>ProgramArguments</key><array>
    <string>/bin/bash</string><string>$(xml "$simulator")</string>
    <string>--base-url</string><string>$(xml "$base_url")</string>
    <string>--category</string><string>microsegmentation</string>
    <string>--count</string><string>$count</string>
    <string>--interval</string><string>0</string>
    <string>--duration</string><string>50</string>
    <string>--timeout</string><string>5</string>
  </array>
  <key>WorkingDirectory</key><string>$(xml "$project_dir")</string>
  <key>RunAtLoad</key><true/>
  <key>StartInterval</key><integer>60</integer>
  <key>ProcessType</key><string>Background</string>
  <key>Umask</key><integer>63</integer>
  <key>StandardOutPath</key><string>$(xml "$log")</string>
  <key>StandardErrorPath</key><string>$(xml "$log")</string>
</dict></plist>
EOF
}

case "$action" in
    start)
        if "$dry_run"; then configuration; exit 0; fi
        if launchctl print "$target" >/dev/null 2>&1; then
            echo "Timer already loaded; stop it before changing options: $target" >&2
            exit 1
        fi
        umask 077
        mkdir -p "$runtime_dir"
        configuration > "$plist"
        plutil -lint "$plist"
        launchctl bootstrap "gui/$(id -u)" "$plist"
        printf 'Timer loaded: %s\nUp to %s records every 60 seconds.\nLog: %s\n' "$label" "$count" "$log"
        ;;
    stop)
        launchctl bootout "$target"
        printf 'Timer unloaded: %s\nExisting database records and logs are preserved.\n' "$label"
        ;;
    status)
        launchctl print "$target"
        printf '\nLog: %s\n' "$log"
        ;;
esac
