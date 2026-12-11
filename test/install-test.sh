#!/usr/bin/env bash
# Runs install.sh against a pretend Fire TV. Needs no device and no network.
set -euo pipefail
cd "$(dirname "$0")/.."
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
mkdir "$T/bin" "$T/assets"
echo app > "$T/assets/LiQuiD.apk"; (cd "$T/assets" && sha256sum LiQuiD.apk > SHA256SUMS)
cat > "$T/bin/adb" <<'FAKE'
#!/usr/bin/env bash
case "$*" in *get-state) echo device; exit ;; connect*) exit ;; esac
shift 2
case "$*" in
  "shell getprop ro.product.manufacturer") echo "${MAKER:-Amazon}" ;;
  "shell getprop ro.build.version.sdk") echo 28 ;;
  "shell getprop ro.serialno") echo TEST1 ;;
  "shell getprop ro.product.cpu.abi") echo armeabi-v7a ;;
  "shell settings get secure enabled_"*) cat "$FAKE/helpers" ;;
  "shell settings put secure enabled_"*) echo "${*: -1}" > "$FAKE/helpers" ;;
  "shell settings delete secure enabled_"*) echo null > "$FAKE/helpers" ;;
  # Like a real Cube: it cuts the label short, and after an update keeps the helper's old permissions until the next install.
  "shell dumpsys accessibility") grep -q local.foyer "$FAKE/helpers" && echo "services:{Service[label=LiQuiD Home button hel…, feedbackType[FEEDBACK_GENERIC], capabilities=$([ -f "$FAKE/stale" ] && echo 1 || echo 33), eventTypes=X]}" ;;
  "shell pm list packages"*) ;;
  "shell pm disable-user"*|"shell pm enable"*) echo "$*" >> "$FAKE/log" ;;
  "shell pm list features") [ -n "${LEANBACK:-}" ] && echo feature:android.software.leanback ;;
  install*) echo "$* $(cat "${*: -1}")" >> "$FAKE/log"
    if [ -f "$FAKE/stale" ]; then rm "$FAKE/stale"; elif grep -q local.foyer "$FAKE/helpers"; then touch "$FAKE/stale"; fi ;;
  uninstall*) echo "$1" >> "$FAKE/log" ;;
esac
FAKE
chmod +x "$T/bin/adb"
echo pack > "$T/assets/icons.apk"; echo send32 > "$T/assets/ls32.apk"; echo send64 > "$T/assets/ls64.apk"
cat > "$T/bin/curl" <<'FAKE'
#!/usr/bin/env bash
out=; for a; do [ "$prev" = -o ] && out=$a; prev=$a; done
h() { if [ -f "$FAKE/badsum" ]; then printf '0%.0s' $(seq 64); else sha256sum "$FAKE/assets/$1" | cut -d' ' -f1; fi; }
case "${*: -1}" in
  https://api.github.com/*) [ -f "$FAKE/offline" ] && exit 22 ;;&
  https://api.github.com/repos/SicMundus86/*)
    printf '{"assets":[{"name":"P.apk","digest":"sha256:%s","browser_download_url":"https://github.com/SicMundus86/ProjectivyIconPack/releases/download/1/P.apk"}]}' "$(h icons.apk)" ;;
  https://api.github.com/repos/localsend/*)
    printf '{"assets":[{"name":"a","digest":"sha256:%s",\n"browser_download_url":"https://github.com/localsend/localsend/releases/download/v1/LocalSend-1-android-arm32v7.apk"},{"name":"b","digest":"sha256:%s","browser_download_url":"https://github.com/localsend/localsend/releases/download/v1/LocalSend-1-android-arm64v8.apk"}]}' "$(h ls32.apk)" "$(h ls64.apk)" ;;
  *SicMundus86*) cp "$FAKE/assets/icons.apk" "$out" ;;
  *arm32v7*) cp "$FAKE/assets/ls32.apk" "$out" ;;
  *arm64v8*) cp "$FAKE/assets/ls64.apk" "$out" ;;
esac
FAKE
chmod +x "$T/bin/curl"
export PATH="$T/bin:$PATH" FAKE="$T" XDG_STATE_HOME="$T/state" LIQUID_ASSET_DIR="$T/assets" LIQUID_WAIT=0
G=local.foyer/local.foyer.Guard; P=com.spocky.projengmenu/.services.X; O=org.reader/.Talk
is() { [ "$(cat "$T/helpers")" = "$1" ] || { echo "FAIL $2: $(cat "$T/helpers")"; exit 1; }; }
run() { bash install.sh "$@" >/dev/null; }
for before in null "$O" "$P" "$P:$O"; do
  echo "$before" > "$T/helpers"
  case "$before" in *"$O"*) want="$O:$G" ;; *) want="$G" ;; esac
  run 10.0.0.2; is "$want" "install over $before"
  run 10.0.0.2; is "$want" "update over $before"
  run --uninstall 10.0.0.2; is "$before" "uninstall back to $before"
done
# The icon pack comes along by default, is skipped with --no-icons, and a damaged one is never installed.
# LocalSend only when asked for, and the build for this TV's processor.
echo null > "$T/helpers"; : > "$T/log"; run 10.0.0.2; grep -q ' pack$' "$T/log" || { echo "FAIL icon pack not installed"; exit 1; }
! grep -q send "$T/log" || { echo "FAIL LocalSend installed without asking"; exit 1; }
: > "$T/log"; run --no-icons --localsend 10.0.0.2; ! grep -q ' pack$' "$T/log" || { echo "FAIL --no-icons installed it"; exit 1; }
grep -q ' send32$' "$T/log" && ! grep -q send64 "$T/log" || { echo "FAIL wrong or no LocalSend: $(cat "$T/log")"; exit 1; }
: > "$T/log"; touch "$T/badsum"; run --localsend 10.0.0.2; ! grep -qE ' (pack|send32|send64)$' "$T/log" || { echo "FAIL damaged add-on installed"; exit 1; }
grep -q LiQuiD.apk "$T/log" || { echo "FAIL LiQuiD not installed when the add-ons failed"; exit 1; }
rm "$T/badsum"; run --uninstall 10.0.0.2
# GitHub unreachable for add-ons: LiQuiD is still installed and the script finishes.
: > "$T/log"; touch "$T/offline"; bash install.sh --localsend 10.0.0.2 | grep -q '^Done\.' || { echo "FAIL stopped when add-ons were unreachable"; exit 1; }
rm "$T/offline"; run --uninstall 10.0.0.2
# A helper turned on after installing survives uninstall; the other launcher's helper comes back.
echo "$P" > "$T/helpers"; run 10.0.0.2; echo "$G:$O" > "$T/helpers"; run --uninstall 10.0.0.2; is "$O:$P" "uninstall keeps a later helper"
echo null > "$T/helpers"
refuses() { if "$@" >/dev/null 2>&1; then echo "FAIL accepted: $*"; exit 1; fi; }
: > "$T/log"
refuses bash install.sh 'x; reboot'
refuses env MAKER=Other bash install.sh 10.0.0.2
[ ! -s "$T/log" ] || { echo "FAIL something was installed on a phone"; exit 1; }
MAKER=Xiaomi LEANBACK=1 run --no-icons --no-localsend 10.0.0.2; grep -q LiQuiD.apk "$T/log" || { echo "FAIL Android TV refused"; exit 1; }
grep -q 'disable-user --user 0 com.google.android.tvlauncher' "$T/log" || { echo "FAIL Google's home screen left on"; exit 1; }
MAKER=Xiaomi LEANBACK=1 run --uninstall 10.0.0.2; grep -q 'pm enable com.google.android.tvlauncher' "$T/log" || { echo "FAIL Google's home screen not brought back"; exit 1; }
: > "$T/log"; run --no-icons --no-localsend 10.0.0.2; ! grep -q disable-user "$T/log" || { echo "FAIL a Fire TV launcher was touched"; exit 1; }
run --uninstall 10.0.0.2; : > "$T/log"
echo damaged > "$T/assets/LiQuiD.apk"; refuses bash install.sh 10.0.0.2
[ ! -s "$T/log" ] || { echo "FAIL something was installed"; exit 1; }
echo "install-test PASS"
