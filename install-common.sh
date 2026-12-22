#!/usr/bin/env bash
set -e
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
echo "Installing revocart-common with JDK 25..."
./mvnw -q -pl infrastructure/revocart-common install -DskipTests "$@"
echo "revocart-common installed. You can now open or build any service module."
