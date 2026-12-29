#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: bash scripts/security-simulator.sh <start|stop|status|run|once> [options]
  start       Run the unified simulator in the macOS background until stopped
  stop        Unload this workspace's simulator; preserve data and state
  status      Show launchd state and last exit code
  run         Run in this terminal; Ctrl+C stops
  once        Run one cycle of all three categories
  --dry-run   With start, preview plist; with once, read assets and preview JSON
  --base-url URL              Gateway origin (default: http://127.0.0.1:8080)
  --refresh-interval N        Asset refresh seconds (default: 60)
  --compliance-interval N     Compliance scan seconds (default: 300)
  --defense-interval N        Defense event cycle seconds (default: 60)
  --flow-interval N           Flow cycle seconds (default: 5)
  --flow-count N              Maximum flows per cycle (default: 3)
  --timeout N                 Request timeout seconds (default: 5)
Requires Node.js 16+; no npm packages. Test environments only.
No login auto-start. Stop the old microsegmentation timer before using this runner.
EOF
}

action=${1:-}
if [[ "$action" == --help ]]; then usage; exit 0; fi
case "$action" in
    start|stop|status|run|once) shift ;;
    *) usage >&2; exit 2 ;;
esac
dry_run=false
options=(--base-url http://127.0.0.1:8080)
while (($#)); do
    case "$1" in
        --help) usage; exit 0 ;;
        --dry-run) dry_run=true; shift ;;
        --base-url|--refresh-interval|--compliance-interval|--defense-interval|--flow-interval|--flow-count|--timeout)
            if (($# < 2)); then echo "Missing value for $1" >&2; exit 2; fi
            options+=("$1" "$2"); shift 2 ;;
        *) echo "Unknown option: $1" >&2; exit 2 ;;
    esac
done
if "$dry_run" && [[ "$action" != start && "$action" != once ]]; then
    echo "dry-run is only supported for start and once" >&2
    exit 2
fi
project_dir=$(cd "$(dirname "$0")/.." && pwd -P)
simulator="$project_dir/scripts/security-simulator.cjs"
node=$(command -v node) || { echo "Node.js 16+ is required" >&2; exit 1; }
"$node" -e 'if (Number(process.versions.node.split(".")[0]) < 16) process.exit(1)' \
    || { echo "Node.js 16+ is required" >&2; exit 1; }
"$node" "$simulator" "${options[@]}" --check-options
if [[ "$action" == once || "$action" == run ]]; then
    if [[ "$action" == once ]]; then options+=(--once); fi
    if "$dry_run"; then options+=(--dry-run); fi
    exec "$node" "$simulator" "${options[@]}"
fi
if [[ "$(uname -s)" != Darwin ]]; then
    echo "Background controls require macOS launchd; use run on other systems" >&2
    exit 2
fi
workspace_id=$(printf '%s' "$project_dir" | cksum | awk '{print $1}')
label="com.agentstudy.security-simulator.$workspace_id"
target="gui/$(id -u)/$label"
runtime_dir="$project_dir/.runtime"
plist="$runtime_dir/security-simulator.plist"
log="$runtime_dir/security-simulator.log"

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
    <string>$(xml "$node")</string><string>$(xml "$simulator")</string>
EOF
    for argument in "${options[@]}"; do
        printf '    <string>%s</string>\n' "$(xml "$argument")"
    done
    cat <<EOF
  </array>
  <key>WorkingDirectory</key><string>$(xml "$project_dir")</string>
  <key>RunAtLoad</key><true/>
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
            echo "Simulator already loaded; stop it before changing options" >&2; exit 1
        fi
        if launchctl print "gui/$(id -u)/com.agentstudy.microsegmentation.$workspace_id" >/dev/null 2>&1; then
            echo "Stop the old timer first: bash scripts/microsegmentation-timer.sh stop" >&2; exit 1
        fi
        umask 077
        mkdir -p "$runtime_dir"
        configuration > "$plist"
        plutil -lint "$plist"
        launchctl bootstrap "gui/$(id -u)" "$plist"
        launchctl print "$target"
        printf '\nSimulator job loaded; check the log for asset refresh and acknowledged deliveries.\nLog: %s\n' "$log"
        ;;
    stop)
        launchctl bootout "$target"
        printf 'Simulator unloaded. Existing PG/ES records and local state are preserved.\n'
        ;;
    status)
        launchctl print "$target"
        printf '\nLog: %s\n' "$log"
        ;;
esac
