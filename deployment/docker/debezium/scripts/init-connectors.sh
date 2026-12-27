#!/bin/sh

set -eu

CONNECT_URL="${CONNECT_URL:-http://debezium-connect:8083}"
MAX_ATTEMPTS="${MAX_ATTEMPTS:-30}"
RETRY_DELAY_SECONDS="${RETRY_DELAY_SECONDS:-2}"

wait_for_connect() {
  attempts=0
  until curl --fail --silent --show-error --connect-timeout 3 --max-time 5 \
    "${CONNECT_URL}/connectors" >/dev/null; do
    attempts=$((attempts + 1))
    if [ "$attempts" -ge "$MAX_ATTEMPTS" ]; then
      echo "Kafka Connect REST API did not become ready after ${MAX_ATTEMPTS} attempts" >&2
      return 1
    fi
    echo "Waiting for Kafka Connect REST API..."
    sleep "$RETRY_DELAY_SECONDS"
  done
}

register_connector() {
  connector_name="$1"
  config_file="$2"
  echo "Registering/updating ${connector_name}"
  curl --fail --silent --show-error --request PUT \
    --header 'Content-Type: application/json' \
    --data-binary "@${config_file}" \
    "${CONNECT_URL}/connectors/${connector_name}/config"
}

wait_for_connect
register_connector catalog-outbox-connector /connectors/catalog-outbox.json
register_connector order-outbox-connector /connectors/order-outbox.json