#!/usr/bin/env bash
# Start all RevoCart services (or a chosen subset) in the background with
# JDK 25, the local profile and the values from .env.
# Usage:
#   ./run-all-services.sh                  start all services
#   ./run-all-services.sh eureka payment   start only these services
#   ./run-all-services.sh stop             stop services started by this script
#   ./run-all-services.sh status           show the state of each service
set -u

RUN_DIR="logs/run"
PID_DIR="$RUN_DIR/pids"
ALL_SERVICES="eureka identity catalog-search inventory-refurb pricing-checkout payment order-fulfillment operations reporting support-notification gateway"
WAIT_SECONDS=150

resolve_module() {
  local input="${1%/}"
  if [ -f "$input/pom.xml" ]; then
    echo "$input"
    return 0
  fi
  local name="${input#services/}"
  name="${name#infrastructure/}"
  name="${name#revocart-}"
  name="${name%-service}"
  if [ -d "services/revocart-$name-service" ]; then
    echo "services/revocart-$name-service"
  elif [ -d "infrastructure/revocart-$name" ]; then
    echo "infrastructure/revocart-$name"
  elif [ -d "services/$name" ]; then
    echo "services/$name"
  else
    return 1
  fi
}

short_name() {
  local name
  name=$(basename "$1")
  name="${name#revocart-}"
  echo "${name%-service}"
}

port_of() {
  sed -n 's/^[[:space:]]*port:[[:space:]]*\([0-9][0-9]*\).*/\1/p' \
    "$1/src/main/resources/application.yml" | head -1
}

port_open() {
  (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
}

# Print the HTTP status code from /actuator/health, or 000 on no response.
health_code() {
  local port="$1" code
  code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 \
    "http://127.0.0.1:$port/actuator/health" 2>/dev/null)
  echo "${code:-000}"
}

health_text() {
  case "$1" in
    200) echo "UP (HTTP 200)" ;;
    000|'') echo "no response" ;;
    *) echo "HTTP $1" ;;
  esac
}

pid_alive() {
  [ -f "$PID_DIR/$1.pid" ] && kill -0 "$(cat "$PID_DIR/$1.pid")" 2>/dev/null
}

stop_pid() {
  local pid="$1"
  if command -v taskkill >/dev/null 2>&1; then
    local winpid
    winpid=$(cat "/proc/$pid/winpid" 2>/dev/null || echo "$pid")
    taskkill //F //T //PID "$winpid" >/dev/null 2>&1 || kill "$pid" 2>/dev/null
  else
    kill "$pid" 2>/dev/null
  fi
}

stop_all() {
  local found=0
  if [ -d "$PID_DIR" ]; then
    for file in "$PID_DIR"/*.pid; do
      [ -f "$file" ] || continue
      local name pid
      name=$(basename "$file" .pid)
      pid=$(cat "$file")
      if kill -0 "$pid" 2>/dev/null; then
        echo "Stopping $name (PID $pid)..."
        stop_pid "$pid"
        found=1
      fi
      rm -f "$file"
    done
  fi
  if [ "$found" -eq 0 ]; then
    echo "No services started by this script are running."
  else
    echo "Stopped services in $PID_DIR."
  fi
}

show_status() {
  printf "%-24s %-8s %-38s %s\n" "SERVICE" "PORT" "STATE" "HEALTH"
  for service in $ALL_SERVICES; do
    local module port state health
    module=$(resolve_module "$service") || continue
    port=$(port_of "$module")
    if pid_alive "$service"; then
      state="running (script, PID $(cat "$PID_DIR/$service.pid"))"
    elif [ -n "$port" ] && port_open "$port"; then
      state="port in use (maybe started elsewhere)"
    else
      state="stopped"
    fi
    if [ -n "$port" ] && port_open "$port"; then
      health=$(health_text "$(health_code "$port")")
    else
      health="-"
    fi
    printf "%-24s %-8s %-38s %s\n" "$service" "${port:-?}" "$state" "$health"
  done
}

if [ "${1:-}" = "stop" ]; then
  stop_all
  exit 0
fi
if [ "${1:-}" = "status" ]; then
  show_status
  exit 0
fi

# Choose the services to start.
if [ $# -eq 0 ]; then
  requested="$ALL_SERVICES"
else
  requested="$*"
fi

services=()
modules=()
for input in $requested; do
  if [ "$input" = "all" ]; then
    for service in $ALL_SERVICES; do
      module=$(resolve_module "$service") || continue
      services+=("$service")
      modules+=("$module")
    done
    continue
  fi
  module=$(resolve_module "$input") || {
    echo "ERROR: Unknown service '$input'." >&2
    echo "Services: all $ALL_SERVICES" >&2
    exit 1
  }
  services+=("$(short_name "$module")")
  modules+=("$module")
done

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/java" ]; then
  echo "ERROR: JAVA_HOME is not set or does not point to a JDK." >&2
  echo "Set JAVA_HOME to JDK 25 and run this script again." >&2
  exit 1
fi
if ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q 'version "25\.'; then
  echo "ERROR: RevoCart requires JDK 25, but JAVA_HOME points to:" >&2
  "$JAVA_HOME/bin/java" -version 2>&1 | head -1 >&2
  echo "Set JAVA_HOME to JDK 25 and run this script again." >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:$PATH"

if [ -f .env ]; then
  set -a
  . ./.env
  set +a
  echo "Loaded values from .env"
else
  echo "WARN: No .env file found. Using default values." >&2
fi

mkdir -p "$PID_DIR"

echo "Installing revocart-common with JDK 25..."
./mvnw -q -pl infrastructure/revocart-common install -DskipTests || exit 1

module_list=$(IFS=,; echo "${modules[*]}")
echo "Compiling: $module_list..."
./mvnw -q -pl "$module_list" -am compile -DskipTests || exit 1

failed=0
results=()
healths=()
ports=()
for i in "${!services[@]}"; do
  service="${services[$i]}"
  module="${modules[$i]}"
  port=$(port_of "$module")
  ports[$i]="$port"
  log="$RUN_DIR/$service.log"

  if [ -n "$port" ] && port_open "$port"; then
    health=$(health_code "$port")
    echo "[$service] Port $port is already in use. Skipping."
    results[$i]="skipped"
    healths[$i]=$(health_text "$health")
    continue
  fi

  if [ -f "$PID_DIR/$service.pid" ] && ! pid_alive "$service"; then
    rm -f "$PID_DIR/$service.pid"
  fi
  if pid_alive "$service"; then
    health=$(health_code "$port")
    echo "[$service] Already running (PID $(cat "$PID_DIR/$service.pid")). Skipping."
    results[$i]="already running"
    healths[$i]=$(health_text "$health")
    continue
  fi

  echo "[$service] Starting $module with profile local (log: $log)..."
  ./mvnw -pl "$module" spring-boot:run \
    "-Dspring-boot.run.profiles=local" \
    "-Dspring-boot.run.fork=false" > "$log" 2>&1 &
  echo $! > "$PID_DIR/$service.pid"

  started=0
  health="000"
  deadline=$(( $(date +%s) + WAIT_SECONDS ))
  while [ "$(date +%s)" -lt "$deadline" ]; do
    if [ -n "$port" ]; then
      health=$(health_code "$port")
      if [ "$health" = "200" ]; then
        started=1
        break
      fi
    fi
    if ! pid_alive "$service"; then
      break
    fi
    echo "[$service] Waiting for /actuator/health (port $port, HTTP ${health})..."
    sleep 2
  done

  if [ "$started" -eq 1 ]; then
    echo "[$service] UP on port $port (health HTTP 200)."
    results[$i]="started"
    healths[$i]=$(health_text "$health")
  else
    echo "[$service] FAILED: /actuator/health did not return 200. Last log lines:" >&2
    tail -20 "$log" >&2
    failed=1
    results[$i]="failed"
    healths[$i]=$(health_text "$health")
    if pid_alive "$service"; then
      stop_pid "$(cat "$PID_DIR/$service.pid")"
    fi
    rm -f "$PID_DIR/$service.pid"
  fi
done

echo
echo "Health summary"
printf "%-24s %-6s %-16s %s\n" "SERVICE" "PORT" "RESULT" "HEALTH"
for i in "${!services[@]}"; do
  printf "%-24s %-6s %-16s %s\n" \
    "${services[$i]}" "${ports[$i]:-?}" "${results[$i]:-unknown}" "${healths[$i]:-no response}"
done

if [ "$failed" -ne 0 ]; then
  echo "Some services failed to start. Check logs in $RUN_DIR." >&2
  exit 1
fi
echo "Done. Logs are in $RUN_DIR. Stop with: ./run-all-services.sh stop"
