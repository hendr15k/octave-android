#!/bin/sh
# Einziger unterstuetzter Build-Einstieg: laedt die Signatur aus der Umgebung.
set -eu
set -a
. "${OCTAVE_SIGNING_ENV:-/root/octave-signing/credentials.env}"
set +a
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
exec gradle --no-daemon "$@"
