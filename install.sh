#!/usr/bin/env bash
# LiQuiD installer for Fire TV. Works from Linux and macOS, or WSL on Windows.
#
#   Install or update:  bash install.sh 192.168.1.50
#   Remove:             bash install.sh --uninstall 192.168.1.50
#
# The address is on the TV: Settings > My Fire TV > About > Network.
# Env: LIQUID_ASSET_DIR=/path uses LiQuiD.apk and SHA256SUMS from a folder instead of downloading them.
set -euo pipefail

REPO="Tariq-Anjum/LiQuiD"
PKG=local.foyer # The app's first name was Foyer; the id stays so that updates keep your layout.
HELPER=$PKG/$PKG.Guard
OTHER_HOME='^com\.spocky\.projengmenu/' # Another launcher's helper would fight ours for the Home button.
KEY=enabled_accessibility_services
STATE="${XDG_STATE_HOME:-$HOME/.local/state}/liquid-tv"

die() { echo "LiQuiD: $*" >&2; exit 1; }
tv() { "$ADB" -s "$DEV" shell "$@" </dev/null | tr -d '\r'; }
get_helpers() { tv settings get secure $KEY | sed 's/^null$//'; }
set_helpers() { if [ -n "$1" ]; then tv settings put secure $KEY "$1"; else tv settings delete secure $KEY >/dev/null; fi; }
without() { printf '%s' "$1" | tr ':' '\n' | grep -v -E "$2" | paste -sd: - || true; }
sha_check() { if command -v sha256sum >/dev/null; then sha256sum -c - >/dev/null; else shasum -a 256 -c - >/dev/null; fi; }

find_adb() {
  ADB="$(command -v adb || true)"
  [ -n "$ADB" ] && return
  ADB="$STATE/platform-tools/adb"
  [ -x "$ADB" ] && return
  command -v unzip >/dev/null || die "please install 'adb' or 'unzip' first"
  case "$(uname -s)" in Linux) os=linux ;; Darwin) os=darwin ;; *) die "please install 'adb' first" ;; esac
  echo "Getting Google's adb tool, which talks to the TV..."
  curl -fL --proto '=https' --retry 3 -o "$TMP/adb.zip" "https://dl.google.com/android/repository/platform-tools-latest-$os.zip"
  unzip -q "$TMP/adb.zip" -d "$STATE"
}

connect() {
  "$ADB" connect "$DEV" </dev/null >/dev/null 2>&1 || true
  for try in $(seq 1 30); do
    [ "$("$ADB" -s "$DEV" get-state </dev/null 2>/dev/null || true)" = device ] && return
    [ "$try" = 1 ] && echo "Look at the TV: tick 'Always allow' and choose OK."
    sleep 2
    "$ADB" connect "$DEV" </dev/null >/dev/null 2>&1 || true
  done
  die "could not reach the TV at $DEV. Is ADB debugging on, and is the address right?"
}

fetch() {
  if [ -n "${LIQUID_ASSET_DIR:-}" ]; then cp "$LIQUID_ASSET_DIR/$1" "$TMP/$1"
  else curl -fL --proto '=https' --retry 3 -o "$TMP/$1" "https://github.com/$REPO/releases/latest/download/$1"; fi
}

install_app() {
  fetch SHA256SUMS
  fetch LiQuiD.apk
  (cd "$TMP" && grep '  LiQuiD.apk$' SHA256SUMS | sha_check) || die "the download is damaged, please try again"
  "$ADB" -s "$DEV" install -r "$TMP/LiQuiD.apk" </dev/null || die "the TV refused the app; nothing else was changed"

  now="$(get_helpers)"
  # Remember what was there, once, so that --uninstall can put it back.
  case ":$now:" in *":$HELPER:"*) ;; *) printf '%s' "$now" > "$BEFORE" ;; esac
  others="$(without "$(without "$now" "^$PKG/")" "$OTHER_HOME")"
  # Off and on: Android gives an updated helper its new permissions only when it starts again.
  # An empty list would not stop it (seen on Fire OS 7), so a name that does not exist stands in.
  set_helpers "${others:-$PKG/$PKG.Off}"
  sleep "${LIQUID_WAIT:-3}"
  set_helpers "${others:+$others:}$HELPER"
  tv settings put secure accessibility_enabled 1
  sleep "${LIQUID_WAIT:-3}"
  # 33 = may read the screen (1) and tap (32). An update can still show an older label.
  tv dumpsys accessibility | grep -E 'label=[A-Za-z]+ Home button helper,.*capabilities=33,' >/dev/null \
    || die "the app is installed, but this Fire TV did not start its Home button helper. You can still open LiQuiD like any app."
  tv am start -n $PKG/.Home >/dev/null
  echo "Done. Press Home on your remote: LiQuiD is your home screen now."
}

remove_app() {
  if [ -f "$BEFORE" ]; then set_helpers "$(cat "$BEFORE")"; else set_helpers "$(without "$(get_helpers)" "^$PKG/")"; fi
  "$ADB" -s "$DEV" uninstall $PKG </dev/null
  rm -f "$BEFORE"
  echo "LiQuiD is gone and your earlier home screen is back."
}

main() {
  action=install_app
  [ "${1:-}" = --uninstall ] && { action=remove_app; shift; }
  ip="${1:-}"
  if [ -z "$ip" ]; then
    { printf "Your Fire TV's address (Settings > My Fire TV > About > Network): " > /dev/tty && read -r ip < /dev/tty; } 2>/dev/null \
      || die "please add the TV's address, for example: install.sh 192.168.1.50"
  fi
  printf '%s' "$ip" | grep -E '^[0-9]{1,3}(\.[0-9]{1,3}){3}(:[0-9]+)?$' >/dev/null || die "'$ip' is not an address like 192.168.1.50"
  case "$ip" in *:*) DEV="$ip" ;; *) DEV="$ip:5555" ;; esac
  TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
  mkdir -p "$STATE"
  find_adb
  connect
  [ "$(tv getprop ro.product.manufacturer)" = Amazon ] || die "that device is not a Fire TV"
  [ "$(tv getprop ro.build.version.sdk)" -ge 28 ] || die "LiQuiD needs Fire OS 7 or newer"
  serial="$(tv getprop ro.serialno)"
  BEFORE="$STATE/$(printf '%s' "$serial" | tr -cd 'A-Za-z0-9').helpers"
  $action
}
main "$@"
