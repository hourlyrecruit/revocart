#!/usr/bin/env bash
set -e
if [ ! -x "$JAVA_HOME/bin/java" ] || ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"25\.'; then
  export JAVA_HOME="/c/Users/jiten/.jdks/temurin-25"
fi
export PATH="$JAVA_HOME/bin:$PATH"
echo "Installing revocart-common with JDK 25..."
./mvnw -q -pl infrastructure/revocart-common install -DskipTests "$@"
echo "revocart-common installed. You can now open or build any service module."
