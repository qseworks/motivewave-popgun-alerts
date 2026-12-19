#!/bin/sh
# Use only the desktop runtime libraries. Keep system files, personal files and the network isolated.
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then
  PATH="$JAVA_HOME/bin:$PATH"
elif [ -x /opt/homebrew/opt/openjdk/bin/javac ]; then
  PATH="/opt/homebrew/opt/openjdk/bin:$PATH"
fi
export PATH
app=${MW_CONTENTS:-/Applications/MotiveWave.app/Contents}
sdk="$app/Java/mwave_sdk.jar"
[ -f "$sdk" ] && [ -f "$app/Java/MotiveWave.jar" ] || { echo 'Set MW_CONTENTS to MotiveWave.app/Contents' >&2; exit 1; }
[ -f dist/PopgunAlerts.jar ] || { echo 'Run ./build.sh first' >&2; exit 1; }
mkdir -p build
stage=$(mktemp -d "$PWD/build/sdk.XXXXXX")
mkdir "$stage/home" "$stage/tmp"
javac --release 25 -encoding UTF-8 -Xlint:all -Werror -proc:none \
  -cp "dist/PopgunAlerts.jar:$sdk" -d "$stage/tests" test/popgun/StudyTest.java
cat > "$stage/test.sb" <<'PROFILE'
(version 1)
(allow default)
(deny network*)
(deny file-read-data (subpath (param "REALHOME")))
(allow file-read-data (subpath (param "PROJECT")))
(deny file-write*)
(allow file-write* (subpath (param "STAGE")) (literal "/dev/null"))
PROFILE
realhome=$HOME
HOME="$stage/home" TMPDIR="$stage/tmp" /usr/bin/sandbox-exec \
  -D "REALHOME=$realhome" -D "PROJECT=$PWD" -D "STAGE=$stage" -f "$stage/test.sb" \
  "$(command -v java)" -ea -XX:-UsePerfData -Duser.home="$stage/home" \
  -Djava.awt.headless=true -Djava.io.tmpdir="$stage/tmp" \
  -cp "$PWD/dist/PopgunAlerts.jar:$stage/tests:$sdk:$app/Java/MotiveWave.jar:$app/javafx/*:$app/Java/*" \
  popgun.StudyTest "$stage/preview.png"
mv "$stage/preview.png" dist/PopgunAlerts-preview.png
