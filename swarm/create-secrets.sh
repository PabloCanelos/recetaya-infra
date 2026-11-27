#!/usr/bin/env bash
set -euo pipefail

if [[ $(docker info --format '{{.Swarm.ControlAvailable}}') != true ]]; then
  printf 'Ejecuta este script en el nodo manager.\n' >&2
  exit 1
fi

for secret in mysql_root_password mysql_app_password jwt_secret rabbitmq_config; do
  if docker secret inspect "$secret" >/dev/null 2>&1; then
    continue
  fi

  value=$(openssl rand -hex 32)
  if [[ $secret == rabbitmq_config ]]; then
    printf 'default_user = recetaya\ndefault_pass = %s\n' "$value" | docker secret create "$secret" - >/dev/null
  else
    printf '%s' "$value" | docker secret create "$secret" - >/dev/null
  fi
done
