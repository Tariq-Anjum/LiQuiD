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
  "shell settings get secure enabled_"*) cat "$FAKE/helpers" ;;
  "shell settings put secure enabled_"*) echo "${*: -1}" > "$FAKE/helpers" ;;
  "shell settings delete secure enabled_"*) echo null > "$FAKE/helpers" ;;
  # Like a real Cube: it cuts the label short, and after an update keeps the helper's old permissions until the next install.
  "shell dumpsys accessibility") grep -q local.foyer "$FAKE/helpers" && echo "services:{Service[label=LiQuiD Home button hel…, feedbackType[FEEDBACK_GENERIC], capabilities=$([ -f "$FAKE/stale" ] && echo 1 || echo 33), eventTypes=X]}" ;;
  install*) echo "$1" >> "$FAKE/log"
    if [ -f "$FAKE/stale" ]; then rm "$FAKE/stale"; elif grep -q local.foyer "$FAKE/helpers"; then touch "$FAKE/stale"; fi ;;
  uninstall*) echo "$1" >> "$FAKE/log" ;;
esac
FAKE
chmod +x "$T/bin/adb"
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
refuses() { if "$@" >/dev/null 2>&1; then echo "FAIL accepted: $*"; exit 1; fi; }
: > "$T/log"
refuses bash install.sh 'x; reboot'
refuses env MAKER=Other bash install.sh 10.0.0.2
echo damaged > "$T/assets/LiQuiD.apk"; refuses bash install.sh 10.0.0.2
[ ! -s "$T/log" ] || { echo "FAIL something was installed"; exit 1; }
echo "install-test PASS"
