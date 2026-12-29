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
# hostname|host IP|finding type|scenario|category-specific finding JSON
compliance_scenarios=(
    'lms-web01|10.20.10.11|VULNERABILITY|Teaching platform component vulnerability|{"cveId":"CVE-2024-6387","cvssScore":8.1,"affectedComponent":"openssh"}'
    'jwgl-db01|10.20.11.12|WEAK_PASSWORD|Academic database SSH weak credential|{"serviceName":"SSH","port":22,"accountName":"svc-jwgl"}'
    'tsg-db01|10.20.14.12|HIGH_RISK_PORT|Library database exposed Telnet port|{"port":23,"protocol":"TCP","serviceName":"telnet"}'
    'vod-nginx01|10.20.10.13|MALWARE|Teaching video suspicious file|{"malwareName":"web-update-loader","malwareType":"SUSPICIOUS_SCRIPT","filePath":"/var/tmp/web-update.sh"}'
    'net-dns01|10.20.18.11|FILE_INTEGRITY|Campus DNS configuration changed|{"filePath":"/etc/ssh/sshd_config","changeType":"MODIFIED"}'
    'sso-cas01|10.20.19.11|BASELINE|SSO server SSH baseline mismatch|{"baselineName":"Campus server baseline","checkItem":"SSH PermitRootLogin","expectedValue":"no","actualValue":"yes"}'
)
defense_scenarios=(
    'hpc-login01|10.20.12.11|BRUTE_FORCE|Research SSH repeated login attempts|{"sourceIp":"198.51.100.23","serviceName":"SSH","servicePort":22,"accountName":"svc-hpc","attemptCount":30}'
    'jwgl-web01|10.20.11.11|ILLEGAL_IP_LOGIN|Academic service unapproved login source|{"sourceIp":"198.51.100.24","accountName":"svc-jwgl","authType":"PASSWORD","ipLocation":"Outside campus network"}'
    'net-jump01|10.20.18.15|ILLEGAL_ACCOUNT_LOGIN|Bastion disabled account login|{"accountName":"temporary-operator","sourceIp":"198.51.100.25","authType":"PASSWORD","accountReason":"DISABLED"}'
    'lms-web01|10.20.10.11|REVERSE_SHELL|Teaching server suspicious outbound process|{"processName":"bash","processId":1201,"parentProcess":"java","remoteIp":"203.0.113.80","remotePort":4444}'
    'data-db01|10.20.19.12|ROOTKIT|Data platform suspicious kernel module|{"rootkitName":"suspicious-driver","rootkitType":"KERNEL_MODULE","kernelModule":"unknown_netfilter"}'
    'portal-web01|10.20.19.15|DDOS|Campus portal abnormal request rate|{"sourceIp":"198.51.100.26","attackType":"SYN_FLOOD","protocol":"TCP","targetPort":443,"packetsPerSecond":12000,"bandwidthMbps":10.5}'
    'tsg-eres01|10.20.14.13|APPLICATION_WHITELIST|Library proxy non-whitelisted application|{"processName":"asset-monitor","filePath":"/usr/local/bin/asset-monitor.sh","publisher":"Unknown","action":"BLOCKED"}'
    'lab-instrument01|10.20.12.15|EXTERNAL_DEVICE|Laboratory unapproved USB device|{"deviceType":"USB_STORAGE","deviceName":"USB Mass Storage","deviceId":"usb-001","mountPoint":"/media/usb","accountName":"operator","action":"BLOCKED"}'
    'net-dns01|10.20.18.11|PING_ATTACK|Campus DNS abnormal ICMP rate|{"sourceIp":"198.51.100.27","icmpType":"ECHO_REQUEST","packetSize":64,"packetCount":1000,"thresholdPerSecond":100,"action":"RATE_LIMITED"}'
    'vod-nginx01|10.20.10.13|BUFFER_OVERFLOW|Teaching streaming process anomaly|{"processName":"nginx","processId":1202,"targetModule":"stream-module","overflowTechnique":"STACK_OVERFLOW"}'
    'ykt-db01|10.20.13.11|DISK_FORMAT|Campus card disk operation blocked|{"devicePath":"/dev/sdb","processName":"disk-manager","accountName":"operator"}'
    'sso-cas01|10.20.19.11|PROCESS_PROTECTION|SSO protected process termination attempt|{"protectedProcess":"sshd","protectedProcessId":1203,"operation":"TERMINATE_ATTEMPT","processName":"maintenance-agent","processId":1204}'
)
# hostname|host IP|source IP|destination IP|protocol|destination port|type|severity|scenario|policy
micro_scenarios=(
    'portal-web01|10.20.19.15|198.51.100.23|10.20.19.15|TCP|443|UNAUTHORIZED_CONNECTION|HIGH|Campus portal inbound HTTPS|portal-ingress-https'
    'jy-web01|10.20.15.13|203.0.113.24|10.20.15.13|TCP|80|OTHER|LOW|Career portal inbound HTTP|career-ingress-http'
    'sso-cas01|10.20.19.11|198.51.100.25|10.20.19.11|TCP|443|OTHER|LOW|Campus SSO inbound authentication|sso-ingress-https'
    'tsg-eres01|10.20.14.13|203.0.113.26|10.20.14.13|TCP|8443|OTHER|MEDIUM|Library remote resource access|library-ingress-proxy'
    'lms-web01|10.20.10.11|198.51.100.27|10.20.10.11|TCP|8080|POLICY_VIOLATION|HIGH|Learning platform external application access|teaching-ingress-app'
    'net-jump01|10.20.18.15|203.0.113.28|10.20.18.15|TCP|22|UNAUTHORIZED_CONNECTION|HIGH|Bastion external SSH connection|administration-ingress-ssh'
    'rsc-zp01|10.20.17.14|198.51.100.29|10.20.17.14|TCP|443|OTHER|LOW|Recruitment portal external application|recruitment-ingress-https'
    'smartclass-ctrl01|10.20.10.15|203.0.113.30|10.20.10.15|TCP|3389|TRAFFIC_BLOCKED|CRITICAL|Classroom external remote desktop blocked|classroom-ingress-deny'
    'vod-nginx01|10.20.10.13|10.20.10.13|203.0.113.80|TCP|443|OTHER|LOW|Teaching video CDN access|teaching-cdn-egress'
    'tsg-eres01|10.20.14.13|10.20.14.13|198.51.100.60|TCP|80|POLICY_VIOLATION|MEDIUM|Library external journal access|library-resource-egress'
    'hpc-login01|10.20.12.11|10.20.12.11|203.0.113.90|TCP|9418|TRAFFIC_BLOCKED|HIGH|Research external repository blocked|research-egress-deny'
    'net-dns01|10.20.18.11|10.20.18.11|203.0.113.53|UDP|53|OTHER|LOW|Campus DNS forwarding|dns-forwarding'
    'net-syslog01|10.20.18.14|10.20.18.14|198.51.100.123|UDP|123|OTHER|LOW|Security log server time synchronization|time-synchronization-egress'
    'portal-web01|10.20.19.15|10.20.19.15|203.0.113.25|TCP|587|OTHER|LOW|Campus portal outbound mail submission|mail-submission-egress'
    'xg-web01|10.20.15.11|10.20.15.11|198.51.100.143|TCP|993|OTHER|LOW|Student services notification mailbox access|notification-mail-egress'
    'energy-col01|10.20.13.15|10.20.13.15|203.0.113.188|TCP|8883|POLICY_MISMATCH|MEDIUM|Energy telemetry cloud connection|telemetry-egress-mqtt'
    'lms-web01|10.20.10.11|10.20.10.11|10.20.10.12|TCP|5432|OTHER|LOW|Teaching web to PostgreSQL|teaching-database-access'
    'jwgl-web01|10.20.11.11|10.20.11.11|10.20.11.12|TCP|5236|OTHER|LOW|Academic affairs web to Dameng|academic-database-access'
    'kyxm-web01|10.20.12.13|10.20.12.13|10.20.12.14|TCP|54321|OTHER|LOW|Research project service to Kingbase|research-database-access'
    'xk-web01|10.20.11.13|10.20.11.13|10.20.19.12|TCP|6379|POLICY_MISMATCH|MEDIUM|Course selection service shared cache access|course-selection-cache'
    'net-nms01|10.20.18.13|10.20.18.13|10.20.18.11|UDP|161|OTHER|LOW|Campus monitoring SNMP collection|network-monitoring-snmp'
    'mq-rocketmq01|10.20.19.13|10.20.19.13|10.20.18.14|TCP|6514|OTHER|LOW|Message broker secure audit log forwarding|audit-log-forwarding'
    'apigw-node02|10.20.19.14|10.20.19.14|10.20.19.13|TCP|10911|UNAUTHORIZED_CONNECTION|HIGH|API gateway message broker connection|gateway-message-broker'
    'rsc-web01|10.20.17.11|10.20.17.11|10.20.17.15|TCP|445|LATERAL_MOVEMENT|HIGH|Personnel service archive share access|personnel-archive-access'
)
sent=0
compliance_sequence=0
defense_sequence=0
micro_sequence=0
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
    case "$selected" in
        compliance)
            IFS='|' read -r hostname host_ip finding_type scenario finding_json \
                <<< "${compliance_scenarios[compliance_sequence % ${#compliance_scenarios[@]}]}"
            compliance_sequence=$((compliance_sequence+1))
            common=$(printf '"severity":"%s","title":"Compliance: %s","hostname":"%s","details":{"testData":true,"testBatchId":"%s","sequence":%d}' \
                "$severity" "$scenario" "$hostname" "$batch_id" "$((i+1))")
            payload=$(printf '{"type":"OTHER",%s,"description":"%s","detectedAt":"%s","sourceIp":"198.51.100.23","destinationIp":"%s","hostIp":"%s","findingType":"%s","finding":%s}' \
                "$common" "$scenario" "$now" "$host_ip" "$host_ip" "$finding_type" "$finding_json") ;;
        host-defense)
            IFS='|' read -r hostname host_ip finding_type scenario finding_json \
                <<< "${defense_scenarios[defense_sequence % ${#defense_scenarios[@]}]}"
            defense_sequence=$((defense_sequence+1))
            common=$(printf '"severity":"%s","title":"Host defense: %s","hostname":"%s","details":{"testData":true,"testBatchId":"%s","sequence":%d}' \
                "$severity" "$scenario" "$hostname" "$batch_id" "$((i+1))")
            payload=$(printf '{"type":"OTHER",%s,"description":"%s","discoveredAt":"%s","hostIp":"%s","findingType":"%s","finding":%s,"fixSuggestion":"Review the host security policy and event context"}' \
                "$common" "$scenario" "$now" "$host_ip" "$finding_type" "$finding_json") ;;
        microsegmentation)
            # Interleave the three eight-record groups, including in short mixed batches.
            scenario_index=$(( (micro_sequence % 3) * 8 + (micro_sequence / 3) % 8 ))
            IFS='|' read -r hostname host_ip source_ip destination_ip protocol destination_port type severity scenario policy_name \
                <<< "${micro_scenarios[scenario_index]}"
            micro_sequence=$((micro_sequence+1))
            if [[ "$source_ip" == 10.20.* && "$destination_ip" == 10.20.* ]]; then
                traffic_direction=EAST_WEST
            elif [[ "$source_ip" == 10.20.* ]]; then
                traffic_direction=OUTBOUND
            else
                traffic_direction=INBOUND
            fi
            source_port=$((32768 + RANDOM % 28232))
            common=$(printf '"severity":"%s","title":"%s","hostname":"%s","details":{"testData":true,"testBatchId":"%s","sequence":%d,"trafficDirection":"%s"}' \
                "$severity" "$scenario" "$hostname" "$batch_id" "$((i+1))" "$traffic_direction")
            payload=$(printf '{"type":"%s",%s,"description":"%s: %s:%d -> %s:%d (%s)","detectedAt":"%s","hostIp":"%s","sourceIp":"%s","destinationIp":"%s","sourcePort":%d,"protocol":"%s","destinationPort":%d,"policyName":"%s"}' \
                "$type" "$common" "$scenario" "$source_ip" "$source_port" "$destination_ip" "$destination_port" \
                "$protocol" "$now" "$host_ip" "$source_ip" "$destination_ip" "$source_port" "$protocol" "$destination_port" "$policy_name") ;;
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
