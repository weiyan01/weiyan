#!/usr/bin/env bash
# Launch one project service with the same local connection settings.
set -euo pipefail
cd "$(dirname "$0")/.."
service=${1:-}
case "$service" in
    gateway|resource-service|alert-service|compliance-management-service|host-defense-service|microsegmentation-service) ;;
    *) echo "Usage: bash scripts/run-service.sh <gateway|resource-service|alert-service|compliance-management-service|host-defense-service|microsegmentation-service>" >&2; exit 2 ;;
esac
if [[ ! -f .env ]]; then echo "Missing .env connection settings" >&2; exit 1; fi
set -a
source .env
set +a
if [[ -x /usr/libexec/java_home ]]; then
    # macOS 的父终端可能仍导出 JDK 17；本项目必须显式选择 JDK 25。
    JAVA_HOME=$(/usr/libexec/java_home -v 25)
    export JAVA_HOME
elif [[ -z "${JAVA_HOME:-}" ]]; then
    echo "Set JAVA_HOME to a JDK 25 installation" >&2; exit 1
fi
if ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -Eq 'version "25(\.|")'; then
    echo "This project requires JDK 25; check JAVA_HOME" >&2; exit 1
fi
jar="$service/target/$service-0.0.1-SNAPSHOT.jar"
if [[ ! -f "$jar" ]]; then
    echo "Missing $jar; build first with mvn package -DskipTests using JDK 25" >&2; exit 1
fi
exec "$JAVA_HOME/bin/java" -jar "$jar"
