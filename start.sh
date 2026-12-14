#!/usr/bin/env bash
# Starts the Java retrieval engine and the Next.js frontend; if either exits,
# the container exits too so the orchestrator can restart it.
set -euo pipefail
APP_DIR="${APP_DIR:-/app}"

java -Djava.awt.headless=true -Xmx384m -jar $APP_DIR/engine/mmr.jar serve \
  --index $APP_DIR/engine/index.bin \
  --data $APP_DIR/engine/data/wang \
  --results $APP_DIR/engine/results \
  --host 127.0.0.1 --port 8080 &
ENGINE_PID=$!

# wait (max ~30 s) until the engine answers before accepting web traffic
for _ in $(seq 1 60); do
  if node -e "fetch('http://127.0.0.1:8080/api/meta').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"; then
    break
  fi
  sleep 0.5
done

node $APP_DIR/web/server.js &
WEB_PID=$!

trap 'kill -TERM $ENGINE_PID $WEB_PID 2>/dev/null || true' TERM INT
wait -n $ENGINE_PID $WEB_PID
EXIT=$?
kill -TERM $ENGINE_PID $WEB_PID 2>/dev/null || true
exit $EXIT
