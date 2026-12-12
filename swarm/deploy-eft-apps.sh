#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
source swarm/images.env

services=(recetaya_auth-usuarios recetaya_recetas recetaya_inventario recetaya_dispensacion)
refs=("$AUTH_IMAGE" "$RECETAS_IMAGE" "$INVENTARIO_IMAGE" "$DISPENSACION_IMAGE")
expected=()
for ref in "${refs[@]}"; do
  [[ "$ref" =~ ^ghcr\.io/[^/]+/[^/:]+:[a-f0-9]{40}$ ]]
  expected+=("recetaya-local/${ref##*/}")
done

test -d /srv/recetaya/mysql && findmnt -T /srv/recetaya/mysql >/dev/null || exit 1
mysql_task() {
  docker ps --filter label=com.docker.swarm.service.name=recetaya_mysql --format '{{.ID}}'
}
mysql_before=$(mysql_task)
[[ -n "$mysql_before" ]]
[[ "$(docker inspect --format '{{.State.Health.Status}}' "$mysql_before")" == healthy ]]
storage=$(docker volume inspect --format '{{index .Options "device"}}' recetaya_mysql-data)
[[ "$storage" == /srv/recetaya/mysql ]]
[[ "$(docker node ls --format '{{.Status}} {{.Availability}}' | sort | tr '\n' ';')" == 'Ready Active;Ready Active;' ]]
replicas() {
  docker service ls --filter "name=$1" --format '{{.Replicas}}'
}
actual_image() {
  docker service inspect --format '{{.Spec.TaskTemplate.ContainerSpec.Image}}' "$1"
}
task() {
  docker service ps --filter desired-state=running --format '{{.ID}}' "$1"
}
docker service inspect --format '{{range .Spec.TaskTemplate.ContainerSpec.Env}}{{println .}}{{end}}' recetaya_recetas \
  | grep -qx 'RECETAYA_OUTBOX_ENABLED=true'

probe() {
  local path=$1 code=$2 status
  status=$(curl --max-time 5 -sS -o /dev/null -w '%{http_code}' "http://172.31.11.204:$path")
  printf '%s HTTP %s\n' "$path" "$status"
  [[ "$status" == "$code" ]]
}
health() {
  probe 18081/api/v1/usuarios 403
  probe 18080/api/v1/recetas 200
  probe 18082/api/v1/medicamentos 200
  probe 18084/api/v1/dispensaciones 200
}
protected_hash() {
  python3 - <<'PY'
import hashlib
import json
import urllib.request

targets = [
    (18080, "/api/v1/recetas/1"), (18082, "/api/v1/reservas/1"),
    (18082, "/api/v1/medicamentos/1"), (18082, "/api/v1/sucursales/1"),
    (18082, "/api/v1/stock/1"), (18080, "/api/v1/recetas/3"),
    (18082, "/api/v1/reservas/2"), (18082, "/api/v1/stock/3"),
    (18084, "/api/v1/dispensaciones/2"), (18080, "/api/v1/recetas/4"),
    (18082, "/api/v1/reservas/3"), (18082, "/api/v1/stock/4"),
]
documents = []
for port, path in targets:
    with urllib.request.urlopen(f"http://172.31.11.204:{port}{path}", timeout=7) as response:
        documents.append(json.load(response))
assert documents[0]["estado"] == "STOCK_RESERVADO"
assert documents[1]["estado"] == "ACTIVA"
assert documents[5]["estado"] == documents[6]["estado"] == "DISPENSADA"
assert documents[8]["estado"] == "COMPLETADA"
assert documents[9]["estado"] == "STOCK_RESERVADO"
assert documents[10]["estado"] == "ACTIVA"
print(hashlib.sha256(json.dumps(documents, sort_keys=True).encode()).hexdigest())
PY
}

before=$(protected_hash)
health
for i in "${!services[@]}"; do
  docker image inspect "${expected[i]}" >/dev/null
  [[ "$(replicas "${services[i]}")" == 1/1 ]]
done
changes=0
for i in "${!services[@]}"; do
  service=${services[i]}
  image=${expected[i]}
  if [[ "$(actual_image "$service")" == "$image" ]]; then
    prior_task=$(task "$service")
    [[ -n "$prior_task" ]]
    printf 'SIN CAMBIOS %s %s tarea=%s\n' "$service" "$image" "$prior_task"
    [[ "$(task "$service")" == "$prior_task" ]]
    continue
  fi
  printf 'ACTUALIZANDO %s a %s\n' "$service" "$image"
  timeout 100s docker service update --detach=false --no-resolve-image --image "$image" "$service"
  [[ "$(replicas "$service")" == 1/1 && "$(actual_image "$service")" == "$image" ]]
  health
  ((changes+=1))
done
[[ "$(mysql_task)" == "$mysql_before" ]]
[[ "$(docker inspect --format '{{.State.Health.Status}}' "$mysql_before")" == healthy ]]
[[ "$(docker volume inspect --format '{{index .Options "device"}}' recetaya_mysql-data)" == "$storage" ]]
[[ "$(protected_hash)" == "$before" ]]
health
docker service ls --format '{{.Name}} {{.Replicas}} {{.Image}}'
printf 'MySQL conservó su tarea y volumen; 12 registros protegidos sin cambios\n'
printf 'SERVICIOS_ACTUALIZADOS=%s\n' "$changes"
