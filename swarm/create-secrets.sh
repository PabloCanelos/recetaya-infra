#!/usr/bin/env bash
set -euo pipefail

if [[ $(docker info --format '{{.Swarm.ControlAvailable}}') != true ]]; then
  printf 'Ejecuta este script en el nodo manager.\n' >&2
  exit 1
fi

for secret in mysql_root_password mysql_app_password jwt_secret; do
  if docker secret inspect "$secret" >/dev/null 2>&1; then
    continue
  fi

  value=$(openssl rand -hex 32)
  printf '%s' "$value" | docker secret create "$secret" - >/dev/null
done
