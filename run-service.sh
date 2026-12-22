#!/usr/bin/env bash
# Compile revocart-common and one service with JDK 25, then start it with the
# local profile and the values from .env.
# Usage: ./run-service.sh <service>
set -e

usage() {
  echo "Usage: ./run-service.sh <service>" >&2
  echo "Examples:" >&2
  echo "  ./run-service.sh operations" >&2
  echo "  ./run-service.sh identity" >&2
  echo "  ./run-service.sh catalog-search" >&2
  echo "  ./run-service.sh gateway" >&2
  echo "  ./run-service.sh eureka" >&2
  echo "Available services:" >&2
  for dir in services/* infrastructure/revocart-eureka infrastructure/revocart-gateway; do
    [ -f "$dir/pom.xml" ] || continue
    name=$(basename "$dir")
    name=${name#revocart-}
    name=${name%-service}
    echo "  $name  ($dir)" >&2
  done
}

if [ $# -lt 1 ]; then
  usage
  exit 1
fi

input="${1%/}"

# Find the Maven module for the service name, short name, or path.
if [ -f "$input/pom.xml" ]; then
  module="$input"
else
  name="${input#services/}"
  name="${name#infrastructure/}"
  name="${name#revocart-}"
  name="${name%-service}"
  if [ -d "services/revocart-$name-service" ]; then
    module="services/revocart-$name-service"
  elif [ -d "infrastructure/revocart-$name" ]; then
    module="infrastructure/revocart-$name"
  elif [ -d "services/$name" ]; then
    module="services/$name"
  else
    echo "ERROR: Unknown service '$input'." >&2
    usage
    exit 1
  fi
fi

if [ ! -f "$module/pom.xml" ]; then
  echo "ERROR: '$input' is not a Maven module." >&2
  usage
  exit 1
fi

if [ -z "$JAVA_HOME" ] || [ ! -x "$JAVA_HOME/bin/java" ]; then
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

echo "Installing revocart-common with JDK 25..."
./mvnw -q -pl infrastructure/revocart-common install -DskipTests

echo "Compiling $module..."
./mvnw -q -pl "$module" -am compile -DskipTests

echo "Starting $(basename "$module") with profile local..."
./mvnw -pl "$module" spring-boot:run "-Dspring-boot.run.profiles=local"
