#!/bin/sh
# Produce only extension classes. No SDK, documentation sources or test data in the JAR.
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then
  PATH="$JAVA_HOME/bin:$PATH"
elif [ -x /opt/homebrew/opt/openjdk/bin/javac ]; then
  PATH="/opt/homebrew/opt/openjdk/bin:$PATH"
fi
export PATH
sdk=${MW_SDK:-/Applications/MotiveWave.app/Contents/Java/mwave_sdk.jar}
[ -f "$sdk" ] || { echo 'Set MW_SDK to the path of your mwave_sdk.jar' >&2; exit 1; }
mkdir -p build dist
stage=$(mktemp -d "$PWD/build/run.XXXXXX")
javac -version
javac --release 25 -encoding UTF-8 -proc:none -Xlint:all -Werror \
  -cp "$sdk" -d "$stage/classes" src/popgun/*.java
jar --create --file "$stage/PopgunAlerts.jar" --date 2025-01-01T00:00:00Z -C "$stage/classes" popgun
jar --validate --file "$stage/PopgunAlerts.jar"
javac --release 25 -encoding UTF-8 -proc:none -Xlint:all -Werror \
  -cp "$stage/PopgunAlerts.jar" -d "$stage/test" test/popgun/PopgunTest.java
java -ea -cp "$stage/PopgunAlerts.jar:$stage/test" popgun.PopgunTest
mv "$stage/PopgunAlerts.jar" dist/PopgunAlerts.jar
echo "Built dist/PopgunAlerts.jar"
