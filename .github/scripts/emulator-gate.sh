#!/usr/bin/env bash
# Gate rilis yang gagal tertutup: jalankan connectedDebugAndroidTest, tarik screenshot yang
# ditulis tes dari dalam perangkat, lalu gagalkan job bila bukti tidak lengkap.
#
# Dua hal yang membentuk berkas ini:
# 1. reactivecircus/android-emulator-runner memecah input `script` per baris dan menjalankan tiap
#    baris dengan `sh -c` sendiri (src/script-parser.ts), jadi variabel dan loop multi-baris
#    tidak bertahan. Logika harus di dalam satu berkas.
# 2. Gradle dijalankan di FOREGROUND dengan `tee` supaya kegagalan tes terlihat di log job, dan
#    `set -euo pipefail` dipakai supaya kegagalan tidak tertelan; perintah yang boleh gagal
#    diberi `|| true` eksplisit.
set -euo pipefail

SHOTS=${SHOTS_DIR:-artifacts/screenshots}
DEVICE_DIR=${DEVICE_DIR:-/sdcard/Android/data/dev.rollinkxx.openhands/files/screenshots}
TEST_LOG=${TEST_LOG:-emulator-test.log}
LOGCAT_LOG=${LOGCAT_LOG:-emulator-logcat.txt}
# MascotPlacementTest menulis 5 tangkapan panggung dan 5 tangkapan layar penuh, satu per keadaan.
MIN_STAGE_SHOTS=${MIN_STAGE_SHOTS:-2}
MIN_LAYAR_SHOTS=${MIN_LAYAR_SHOTS:-2}
# SHA commit diteruskan ke tes supaya sidecar placement.json menyebut build yang diukur.
COMMIT_SHA=${GITHUB_SHA:-$(git rev-parse --short HEAD 2>/dev/null || echo tidak-diketahui)}
# Sharding per kelas (opsional, untuk matrix CI): SHARD_CLASSES berisi daftar FQCN
# kelas androidTest yang harus dijalankan job ini, dipisah koma, diteruskan sebagai
# -Pandroid.testInstrumentationRunnerArguments.class=<daftar>. Kosong = semua kelas
# (perilaku lama). Gerbang jumlah screenshot hanya berlaku untuk shard yang menjalankan
# MascotPlacementTest (SHARD_REQUIRE_SHOTS=1); shard lain dimatikan jumlahnya,
# tetapi kegagalan test tetap fail-closed. Kegagalan adb pull juga hanya menggagalkan
# shard berscreenshot: shard lain memang tidak menulis folder screenshot sama sekali,
# sehingga pull selalu "No such file or directory" (terbukti di run 53130958712).
SHARD_CLASSES=${SHARD_CLASSES:-}
SHARD_REQUIRE_SHOTS=${SHARD_REQUIRE_SHOTS:-1}
SHARD_ARG=""
if [ -n "$SHARD_CLASSES" ]; then
  SHARD_ARG="-Pandroid.testInstrumentationRunnerArguments.class=$SHARD_CLASSES"
  echo "shard classes=$SHARD_CLASSES require_shots=$SHARD_REQUIRE_SHOTS"
fi
# Tanpa --no-daemon: daemon Gradle mengurangi biaya startup JVM dan memakai ulang
# configuration cache antar-invokasi. --configuration-cache hanya menyimpan konfigurasi
# build; bila proyek belum kompatibel, Gradle gagal eksplisit dan flag ini bisa dicabut.
GRADLE_CMD=${GRADLE_CMD:-gradle connectedDebugAndroidTest --configuration-cache --stacktrace $SHARD_ARG -Pandroid.testInstrumentationRunnerArguments.commitSha=$COMMIT_SHA}

mkdir -p "$SHOTS"
STATUS=0

adb logcat -c || true
adb logcat -v time > "${LOGCAT_LOG%.txt}-live.txt" 2>&1 &
LOGCAT_PID=$!

echo "menjalankan: $GRADLE_CMD"
# shellcheck disable=SC2086 # GRADLE_CMD sengaja dipecah menjadi argumen.
if ! $GRADLE_CMD 2>&1 | tee "$TEST_LOG"; then
  STATUS=1
  echo "::error::connectedDebugAndroidTest gagal, lihat $TEST_LOG"
fi

kill "$LOGCAT_PID" 2>/dev/null || true
adb logcat -d -v time > "$LOGCAT_LOG" || true
grep -h "MascotQA" "$LOGCAT_LOG" || true

PULL_OK=0
adb shell ls -la "$DEVICE_DIR" || true
if adb pull "$DEVICE_DIR" "$SHOTS/perangkat"; then
  PULL_OK=1
fi
# The app's own external files dir is not always readable by `adb pull` on API 30+; the test also
# copies every capture to a shell-readable folder, so accept either source.
SHARED_DIR=${SHARED_DIR:-/sdcard/Download/mascot-qa}
if adb pull "$SHARED_DIR" "$SHOTS/perangkat-shared"; then
  PULL_OK=1
fi

SIDECAR=$(find "$SHOTS" -type f -name placement.json -print -quit || true)
if [ -n "$SIDECAR" ]; then
  echo "--- placement.json ($SIDECAR) ---"
  cat "$SIDECAR"
fi

echo "--- isi artifact ---"
find "$SHOTS" -name '*.png' -size +1k -printf '%10s  %p\n' | sort -k2 || true

STAGE_SHOTS=$(find "$SHOTS" -type f -name 'mascot-*.png' -size +1k 2>/dev/null | wc -l) || true
LAYAR_SHOTS=$(find "$SHOTS" -type f -name 'layar-*.png' -size +1k 2>/dev/null | wc -l) || true
echo "hasil: tests=$STATUS stage_shots=$STAGE_SHOTS layar_shots=$LAYAR_SHOTS pull=$PULL_OK"

if [ "$PULL_OK" -ne 1 ]; then
  if [ "$SHARD_REQUIRE_SHOTS" = "1" ]; then
    echo "::error::adb pull $DEVICE_DIR gagal; screenshot terukur tidak ada"
    STATUS=1
  else
    echo "adb pull gagal (diharapkan untuk shard ini: tidak ada screenshot yang ditulis); gerbang pull dimatikan"
  fi
fi
if [ "$STAGE_SHOTS" -lt "$MIN_STAGE_SHOTS" ]; then
  if [ "$SHARD_REQUIRE_SHOTS" = "1" ]; then
    echo "::error::screenshot panggung hanya $STAGE_SHOTS, minimal $MIN_STAGE_SHOTS keadaan"
    STATUS=1
  else
    echo "screenshot panggung $STAGE_SHOTS (gerbang jumlah dimatikan untuk shard ini)"
  fi
fi
if [ "$LAYAR_SHOTS" -lt "$MIN_LAYAR_SHOTS" ]; then
  if [ "$SHARD_REQUIRE_SHOTS" = "1" ]; then
    echo "::error::screenshot layar hanya $LAYAR_SHOTS, minimal $MIN_LAYAR_SHOTS keadaan"
    STATUS=1
  else
    echo "screenshot layar $LAYAR_SHOTS (gerbang jumlah dimatikan untuk shard ini)"
  fi
fi
echo "gate selesai: tests=$STATUS stage_shots=$STAGE_SHOTS layar_shots=$LAYAR_SHOTS pull=$PULL_OK"
exit "$STATUS"
