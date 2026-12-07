#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
set -a
. ./swarm/images.env
set +a

for variable in AUTH_IMAGE RECETAS_IMAGE INVENTARIO_IMAGE DISPENSACION_IMAGE; do
  export "$variable=recetaya-local/${!variable#ghcr.io/receta-ya/}"
done
mountpoint -q /srv/recetaya
docker config inspect recetaya_mysql_init >/dev/null 2>&1 ||
  docker config create recetaya_mysql_init mysql-init.sql >/dev/null
docker node ls
docker stack config -c stack.yml >/dev/null
if ! timeout 90s docker stack deploy --detach=true --resolve-image never \
  -c stack.yml recetaya; then
  docker stack ps recetaya --no-trunc || true
  exit 1
fi
docker stack services recetaya

probe() {
  local path=$1 expected=$2 status
  status=$(docker run --rm --network recetaya_backend curlimages/curl \
    -sS --max-time 5 -o /dev/null -w '%{http_code}' "$path") || return 1
  printf '%s HTTP %s\n' "$path" "$status"
  [[ "$status" == "$expected" ]]
}

deadline=$((SECONDS + 300))
while (( SECONDS < deadline )); do
  mysql_container=$(docker ps --filter label=com.docker.swarm.service.name=recetaya_mysql --format '{{.ID}}' | head -1)
  if [[ -n "$mysql_container" ]] &&
     [[ $(docker inspect --format '{{.State.Health.Status}}' "$mysql_container") == healthy ]]; then
    break
  fi
  sleep 5
done
if (( SECONDS >= deadline )); then
  printf 'MySQL no alcanzó estado healthy dentro del plazo.\n' >&2
  exit 1
fi
printf 'MySQL healthy. Verificando HTTP de los cuatro servicios.\n'

while (( SECONDS < deadline )); do
  if probe http://recetas:8080/api/v1/recetas 200 &&
     probe http://inventario:8082/api/v1/stock 200 &&
     probe http://dispensacion:8084/api/v1/dispensaciones 200 &&
     probe http://auth-usuarios:8081/api/v1/usuarios 403; then
    exit 0
  fi
  sleep 5
done

docker stack ps recetaya --no-trunc
printf 'Los servicios no respondieron con los códigos HTTP esperados.\n' >&2
exit 1
