#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
set -a
. ./swarm/images.env
set +a

docker node ls
docker stack config -c stack.yml >/dev/null
if ! timeout 240s docker stack deploy --with-registry-auth --resolve-image changed \
  --detach=false -c stack.yml recetaya; then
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

for attempt in {1..8}; do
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
