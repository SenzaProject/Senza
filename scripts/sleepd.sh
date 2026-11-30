#!/system/bin/sh
# Senza Addon's - daemon Mode Tidur. Dijalankan sebagai root. Argumen 1 = folder konfigurasi.
DIR="$1"
[ -n "$DIR" ] && [ -d "$DIR" ] || exit 1
PIDF="$DIR/sleep.pid"

# satu instance saja
if [ -f "$PIDF" ]; then
  OLD=$(cat "$PIDF" 2>/dev/null)
  if [ -n "$OLD" ] && [ "$OLD" != "$$" ] && kill -0 "$OLD" 2>/dev/null; then exit 0; fi
fi
echo $$ > "$PIDF"
trap 'rm -f "$PIDF"; exit 0' TERM INT HUP

protected() {
  echo com.android.settings
  settings get secure default_input_method 2>/dev/null | cut -d/ -f1
  cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tail -n 1 | cut -d/ -f1
  settings get secure enabled_accessibility_services 2>/dev/null | tr ':' '\n' | cut -d/ -f1
  settings get secure enabled_notification_listeners 2>/dev/null | tr ':' '\n' | cut -d/ -f1
  cmd role get-role-holders android.app.role.DIALER 2>/dev/null
  cmd role get-role-holders android.app.role.SMS 2>/dev/null
  cat "$DIR/sleep.whitelist" 2>/dev/null
  printf '%s\n' me.weishu.kernelsu com.rifsxd.ksunext com.topjohnwu.magisk org.lsposed.manager
}

kill_apps() {
  P=" $(protected | tr '\n' ' ') "
  n=0
  for pkg in $(pm list packages -3 2>/dev/null | sed 's/^package://'); do
    case "$P" in *" $pkg "*) continue;; esac
    am force-stop "$pkg" 2>/dev/null && n=$((n + 1))
  done
  echo "$(date +%s) $n" > "$DIR/sleep.last"
}

off_since=0
killed=0
while [ -f "$DIR/sleep.enabled" ]; do
  DELAY=$(cat "$DIR/sleep.delay" 2>/dev/null); [ -n "$DELAY" ] || DELAY=60
  POLL=$(cat "$DIR/sleep.poll" 2>/dev/null); [ -n "$POLL" ] || POLL=5
  W=$(dumpsys power 2>/dev/null | grep -m 1 'mWakefulness=')
  case "$W" in
    *Asleep*|*Dozing*)
      now=$(date +%s)
      [ "$off_since" -eq 0 ] && off_since=$now
      if [ "$killed" -eq 0 ] && [ $((now - off_since)) -ge "$DELAY" ]; then
        kill_apps
        killed=1
      fi
      ;;
    *)
      off_since=0
      killed=0
      ;;
  esac
  sleep "$POLL"
done
rm -f "$PIDF"
