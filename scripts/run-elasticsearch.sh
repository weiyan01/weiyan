#!/usr/bin/env bash
# Local development instance only: loopback networking, no authentication.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ ! -f .env ]]; then echo "Missing .env connection settings" >&2; exit 1; fi
set -a
source .env
set +a
if [[ -z "${ES_HOME:-}" || ! -x "$ES_HOME/bin/elasticsearch" ]]; then
    echo "Set ES_HOME in .env to the installed Elasticsearch directory" >&2; exit 1
fi
exec "$ES_HOME/bin/elasticsearch" \
    -Ecluster.name=agent-study \
    -Enode.name=agent-study-local \
    -Ediscovery.type=single-node \
    -Enetwork.host=127.0.0.1 \
    -Ehttp.port=9200 \
    -Expack.security.enabled=false
