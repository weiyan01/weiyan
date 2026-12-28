#!/usr/bin/env bash
# Send synthetic alerts through the gateway only; never access Elasticsearch directly.
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: bash scripts/simulate-alerts.sh [options]
  --base-url URL    Gateway URL (default: http://localhost:8080)
  --category NAME   all, compliance, host-defense, microsegmentation (default: all)
  --count N         Maximum number of requests (default: 30)
  --interval N      Seconds between requests, integer >= 0 (default: 1)
  --duration N      Maximum seconds before starting another request (default: 60)
  --timeout N       Per-request curl timeout in seconds (default: 10)
  --dry-run         Print generated JSON without sending requests
  --help            Show usage
Only use against test environments. Failed requests are not retried.
EOF
}

base_url=http://localhost:8080
category=all
count=30
interval=1
duration=60
timeout=10
dry_run=false
while (($#)); do
    case "$1" in
        --help) usage; exit 0 ;;
        --dry-run) dry_run=true; shift ;;
        --base-url|--category|--count|--interval|--duration|--timeout)
            if (($# < 2)); then echo "Missing value for $1" >&2; exit 2; fi
            case "$1" in
                --base-url) base_url=$2 ;;
                --category) category=$2 ;;
                --count) count=$2 ;;
                --interval) interval=$2 ;;
                --duration) duration=$2 ;;
                --timeout) timeout=$2 ;;
            esac
            shift 2 ;;
        *) echo "Unknown option: $1" >&2; usage >&2; exit 2 ;;
    esac
done
case "$category" in
    all|compliance|host-defense|microsegmentation) ;;
    *) echo "Invalid category: $category" >&2; exit 2 ;;
esac
for value in "$count" "$interval" "$duration" "$timeout"; do
    if [[ ! "$value" =~ ^(0|[1-9][0-9]{0,5})$ ]]; then
        echo "Numeric options must be integers from 0 to 999999" >&2; exit 2
    fi
done
if ((count < 1 || duration < 1 || timeout < 1)); then
    echo "count, duration and timeout must be positive" >&2; exit 2
fi
if [[ ! "$base_url" =~ ^https?://[^[:space:]]+$ ]]; then
    echo "base-url must be an HTTP(S) URL without whitespace" >&2; exit 2
fi

response_file=$(mktemp)
trap 'rm -f "$response_file"' EXIT
batch_id="sim-$(date -u +%Y%m%dT%H%M%SZ)-$$-$RANDOM"
categories=(compliance host-defense microsegmentation)
severities=(LOW MEDIUM HIGH CRITICAL)
compliance_types=(BRUTE_FORCE PORT_SCAN MALWARE PRIVILEGE_ESCALATION WEB_ATTACK ABNORMAL_LOGIN DATA_EXFILTRATION OTHER)
host_types=(OS SOFTWARE WEB_APP CONFIGURATION WEAK_PASSWORD OTHER)
micro_types=(POLICY_VIOLATION UNAUTHORIZED_CONNECTION LATERAL_MOVEMENT TRAFFIC_BLOCKED POLICY_MISMATCH OTHER)
sent=0
success=0
failed=0
previewed=0
summary() {
    printf 'batch=%s sent=%d success=%d failed=%d previewed=%d\n' "$batch_id" "$sent" "$success" "$failed" "$previewed"
}
trap 'summary; exit 130' INT
trap 'summary; exit 143' TERM
started=$SECONDS
printf 'Test data batch: %s\n' "$batch_id"
for ((i=0; i<count; i++)); do
    if ((SECONDS - started >= duration)); then break; fi
    selected=$category
    if [[ "$category" == all ]]; then selected=${categories[i % 3]}; fi
    severity=${severities[RANDOM % 4]}
    now=$(date -u +%Y-%m-%dT%H:%M:%SZ)
    common=$(printf '"severity":"%s","title":"Synthetic alert %d","hostname":"test-host-%d","details":{"testData":true,"testBatchId":"%s","sequence":%d}' \
        "$severity" "$((i+1))" "$((RANDOM % 10 + 1))" "$batch_id" "$((i+1))")
    case "$selected" in
        compliance)
            type=${compliance_types[RANDOM % ${#compliance_types[@]}]}
            payload=$(printf '{"type":"%s",%s,"detectedAt":"%s","sourceIp":"192.0.2.10","destinationIp":"198.51.100.20"}' "$type" "$common" "$now") ;;
        host-defense)
            type=${host_types[RANDOM % ${#host_types[@]}]}
            payload=$(printf '{"type":"%s",%s,"discoveredAt":"%s","affectedComponent":"synthetic-component","fixSuggestion":"Test data only","cvssScore":%d}' "$type" "$common" "$now" "$((RANDOM % 11))") ;;
        microsegmentation)
            type=${micro_types[RANDOM % ${#micro_types[@]}]}
            payload=$(printf '{"type":"%s",%s,"detectedAt":"%s","sourceIp":"192.0.2.10","destinationIp":"198.51.100.20","protocol":"TCP","destinationPort":5432,"policyName":"synthetic-policy"}' "$type" "$common" "$now") ;;
    esac
    url="${base_url%/}/api/ingest/$selected"
    if "$dry_run"; then
        printf '%s %s\n' "$url" "$payload"
        previewed=$((previewed+1))
    else
        sent=$((sent+1))
        if status=$(curl --silent --show-error --connect-timeout "$timeout" --max-time "$timeout" \
            --output "$response_file" --write-out '%{http_code}' \
            -X POST "$url" -H 'Content-Type: application/json' --data-binary "$payload"); then
            if [[ "$status" == 201 ]]; then
                success=$((success+1))
                printf '%d %s HTTP %s ' "$sent" "$selected" "$status"
                cat "$response_file"; printf '\n'
            else
                failed=$((failed+1))
                printf '%d %s HTTP %s: ' "$sent" "$selected" "$status" >&2
                cat "$response_file" >&2; printf '\n' >&2
            fi
        else
            failed=$((failed+1))
            printf '%d %s: transport failure (not retried)\n' "$sent" "$selected" >&2
        fi
    fi
    remaining=$((duration - (SECONDS - started)))
    if ((i+1 < count && interval > 0 && remaining > 0)); then
        wait_seconds=$interval
        if ((wait_seconds > remaining)); then wait_seconds=$remaining; fi
        sleep "$wait_seconds"
    fi
done
summary
if ((failed > 0)); then exit 1; fi
