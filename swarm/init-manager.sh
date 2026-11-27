#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
  printf 'Uso: bash swarm/init-manager.sh IP_PRIVADA_MANAGER\n' >&2
  exit 2
fi

state=$(docker info --format '{{.Swarm.LocalNodeState}}')
if [[ $state == inactive ]]; then
  docker swarm init --advertise-addr "$1" >/dev/null
elif [[ $(docker info --format '{{.Swarm.ControlAvailable}}') != true ]]; then
  printf 'Ejecuta este script en el nodo manager.\n' >&2
  exit 1
fi

manager=$(docker info --format '{{.Swarm.NodeID}}')
docker node update --label-add recetaya.storage=true "$manager" >/dev/null
docker node ls
