#!/usr/bin/env bash
# Times how long an image takes to answer its first request on a small instance (0.1 CPU, 512 MB).
# Usage: measure-startup.sh <image> [runs]. Expects PostgreSQL on localhost:5432 (see .github/workflows/startup.yml).
set -euo pipefail
image=$1 runs=${2:-3}
for run in $(seq "$runs"); do
  id=$(docker run -d --network host --cpus 0.1 --memory 512m \
    -e SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/taskdb_test \
    -e SPRING_DATASOURCE_USERNAME=taskapi -e DB_PASSWORD=ci-only-password \
    -e JWT_SECRET="$(openssl rand -base64 48)" "$image")
  start=$(date +%s)
  until curl -sf -m 20 -o /dev/null http://localhost:8080/; do
    if [ "$(docker inspect -f '{{.State.Running}}' "$id")" != true ] || [ $(($(date +%s) - start)) -gt 400 ]; then
      docker logs "$id" 2>&1 | tail -40; exit 1
    fi
    sleep 0.5
  done
  ready=$(($(date +%s) - start))
  code=$(curl -s -m 60 -o /dev/null -w '%{http_code}' http://localhost:8080/tasks)
  echo "$image run $run: ready in ${ready}s, /tasks without a token: $code, memory $(docker stats --no-stream --format '{{.MemUsage}}' "$id")"
  docker rm -f "$id" > /dev/null
  [ "$code" = 401 ]
done
