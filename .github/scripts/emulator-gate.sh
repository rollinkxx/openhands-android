#!/usr/bin/env bash
# Gate rilis yang gagal tertutup: jalankan connectedDebugAndroidTest, ambil screencap host untuk
# setiap keadaan yang diukur MascotPlacementTest, lalu gagalkan job bila artifact tidak ada.
#
# Alasan berkas ini ada: reactivecircus/android-emulator-runner memecah input `script` per baris
# dan menjalankan tiap baris dengan `sh -c` terpisah (lihat src/script-parser.ts), sehingga
# variabel, fungsi, dan loop multi-baris tidak bertahan. Semua logika harus di dalam satu berkas.
set -uo pipefail

SHOTS=${SHOTS_DIR:-artifacts/screenshots}
DEVICE_DIR=${DEVICE_DIR:-/sdcard/Android/data/dev.rollinkxx.openhands/files/screenshots}
TEST_LOG=${TEST_LOG:-emulator-test.log}
LOGCAT_LOG=${LOGCAT_LOG:-emulator-logcat.txt}
MIN_HOST_SHOTS=${MIN_HOST_SHOTS:-2}
MIN_STAGE_SHOTS=${MIN_STAGE_SHOTS:-4}
GRADLE_CMD=${GRADLE_CMD:-gradle connectedDebugAndroidTest --no-daemon --stacktrace}
POLL_SECONDS=${POLL_SECONDS:-2}
MAX_POLLS=${MAX_POLLS:-400}

mkdir -p "$SHOTS"

adb logcat -c 2>/dev/null || true
adb logcat -v time > "$LOGCAT_LOG" 2>&1 &
LOGCAT_PID=$!

# shellcheck disable=SC2086 # GRADLE_CMD sengaja dipecah menjadi argumen.
$GRADLE_CMD > "$TEST_LOG" 2>&1 &
GRADLE_PID=$!

# Handshake: tes menulis "<keadaan>.request" lalu menunggu "<keadaan>.done". Screencap host
# diambil dari keadaan yang sama dengan yang diukur, bukan dari tebakan waktu.
for _ in $(seq 1 "$MAX_POLLS"); do
  if ! kill -0 "$GRADLE_PID" 2>/dev/null; then
    break
  fi
  for request in $(adb shell ls "$DEVICE_DIR" 2>/dev/null | tr -d '\r' | grep '\.request$' || true); do
    state=${request%.request}
    if [ -f "$SHOTS/host-$state.png" ]; then
      continue
    fi
    sleep 1
    if adb exec-out screencap -p > "$SHOTS/host-$state.png"; then
      adb shell touch "$DEVICE_DIR/$state.done" 2>/dev/null || true
      echo "screencap host: $state ($(stat -c%s "$SHOTS/host-$state.png") bytes)"
    fi
  done
  sleep "$POLL_SECONDS"
done

wait "$GRADLE_PID"
STATUS=$?
kill "$LOGCAT_PID" 2>/dev/null || true

PULL_OK=0
if adb pull "$DEVICE_DIR" "$SHOTS/perangkat"; then
  PULL_OK=1
fi

echo "--- isi artifact ---"
find "$SHOTS" -name '*.png' -size +1k -printf '%10s  %p\n' | sort -k2 || true

STAGE_SHOTS=$(find "$SHOTS/perangkat" -name '*.png' -size +1k 2>/dev/null | wc -l)
HOST_SHOTS=$(find "$SHOTS" -maxdepth 1 -name 'host-*.png' -size +10k 2>/dev/null | wc -l)
echo "screenshot panggung=$STAGE_SHOTS screencap host=$HOST_SHOTS"

if [ "$STATUS" -ne 0 ]; then
  echo "::error::connectedDebugAndroidTest gagal (exit $STATUS), lihat $TEST_LOG"
fi
if [ "$PULL_OK" -ne 1 ]; then
  echo "::error::adb pull $DEVICE_DIR gagal; screenshot terukur tidak ada"
  STATUS=1
fi
if [ "$HOST_SHOTS" -lt "$MIN_HOST_SHOTS" ]; then
  echo "::error::screencap host hanya $HOST_SHOTS, minimal $MIN_HOST_SHOTS keadaan"
  STATUS=1
fi
if [ "$STAGE_SHOTS" -lt "$MIN_STAGE_SHOTS" ]; then
  echo "::error::screenshot panggung hanya $STAGE_SHOTS, minimal $MIN_STAGE_SHOTS keadaan"
  STATUS=1
fi
echo "gate selesai dengan status $STATUS"
exit "$STATUS"
