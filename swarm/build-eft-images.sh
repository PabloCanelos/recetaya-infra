#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
. ./swarm/images.env
for ref in "$AUTH_IMAGE" "$RECETAS_IMAGE" "$INVENTARIO_IMAGE" "$DISPENSACION_IMAGE"; do
  source_repo=${ref#ghcr.io/receta-ya/}
  repo=${source_repo%%:*}
  revision=${source_repo#*:}
  image="recetaya-local/$source_repo"
  if docker image inspect "$image" >/dev/null 2>&1; then continue; fi
  dir=$(mktemp -d)
  trap 'rm -rf -- "$dir"' EXIT
  git -C "$dir" init -q
  git -C "$dir" fetch --quiet --depth 1 "https://github.com/Receta-ya/$repo.git" "$revision"
  git -C "$dir" checkout --quiet --detach FETCH_HEAD
  test "$(git -C "$dir" rev-parse HEAD)" = "$revision"
  docker run --rm -v recetaya-maven:/root/.m2 -v "$dir:/app" -w /app maven:3.9-eclipse-temurin-21 \
    sh ./mvnw --batch-mode --no-transfer-progress -DskipTests clean package
  docker build --tag "$image" "$dir"
  rm -rf -- "$dir"
  trap - EXIT
done
docker image ls recetaya-local/*
