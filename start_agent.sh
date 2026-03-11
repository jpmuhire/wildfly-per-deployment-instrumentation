#!/usr/bin/env bash

# export SPLUNK_ACCESS_TOKEN=
# export SPLUNK_API_URL=https://api.eu0.signalfx.com
# export SPLUNK_INGEST_URL=https://ingest.eu0.signalfx.com
# export SPLUNK_GATEWAY_URL=unset
# export SPLUNK_HEC_URL=unset

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

usage() {
    cat <<EOF
Usage: $(basename "$0") <command>

Commands:
  collector   Start the OTel Collector (agent_config_debug.yaml)
  wildfly     Start the WildFly application server
  testspan    Send a test span via otel-cli to http://localhost:4318

Options:
  -h, --help  Show this help message
EOF
}

case "${1}" in
    collector)
        /usr/local/bin/otelcol_darwin_arm64 --config "$SCRIPT_DIR/agent_config_debug.yaml"
        ;;
    wildfly)
        export PATH="/opt/homebrew/opt/openjdk/bin:$PATH"
        "$SCRIPT_DIR/java-application-server/wildfly-39.0.1.Final/bin/standalone.sh"
        ;;
    testspan)
        otel-cli span \
            --endpoint http://localhost:4318 \
            --service testservice \
            --attrs service.name=val \
            --name spanname
        ;;
    -h|--help)
        usage
        ;;
    *)
        usage
        exit 1
        ;;
esac
