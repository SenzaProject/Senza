package com.senza.addons;

/** DIHASILKAN dari scripts/sleepd.sh (jangan edit manual; ubah file .sh lalu generate ulang). */
final class SleepScript {
    private SleepScript() {}

    static final String SOURCE =
            "#!/system/bin/sh\n" +
            "# Senza Addon's - daemon Mode Tidur. Dijalankan sebagai root. Argumen 1 = folder konfigurasi.\n" +
            "DIR=\"$1\"\n" +
            "[ -n \"$DIR\" ] && [ -d \"$DIR\" ] || exit 1\n" +
            "PIDF=\"$DIR/sleep.pid\"\n" +
            "\n" +
            "# satu instance saja\n" +
            "if [ -f \"$PIDF\" ]; then\n" +
            "  OLD=$(cat \"$PIDF\" 2>/dev/null)\n" +
            "  if [ -n \"$OLD\" ] && [ \"$OLD\" != \"$$\" ] && kill -0 \"$OLD\" 2>/dev/null; then exit 0; fi\n" +
            "fi\n" +
            "echo $$ > \"$PIDF\"\n" +
            "trap 'rm -f \"$PIDF\"; exit 0' TERM INT HUP\n" +
            "\n" +
            "protected() {\n" +
            "  echo com.android.settings\n" +
            "  settings get secure default_input_method 2>/dev/null | cut -d/ -f1\n" +
            "  cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tail -n 1 | cut -d/ -f1\n" +
            "  settings get secure enabled_accessibility_services 2>/dev/null | tr ':' '\\n' | cut -d/ -f1\n" +
            "  settings get secure enabled_notification_listeners 2>/dev/null | tr ':' '\\n' | cut -d/ -f1\n" +
            "  cmd role get-role-holders android.app.role.DIALER 2>/dev/null\n" +
            "  cmd role get-role-holders android.app.role.SMS 2>/dev/null\n" +
            "  cat \"$DIR/sleep.whitelist\" 2>/dev/null\n" +
            "  printf '%s\\n' me.weishu.kernelsu com.rifsxd.ksunext com.topjohnwu.magisk org.lsposed.manager\n" +
            "}\n" +
            "\n" +
            "kill_apps() {\n" +
            "  P=\" $(protected | tr '\\n' ' ') \"\n" +
            "  n=0\n" +
            "  for pkg in $(pm list packages -3 2>/dev/null | sed 's/^package://'); do\n" +
            "    case \"$P\" in *\" $pkg \"*) continue;; esac\n" +
            "    am force-stop \"$pkg\" 2>/dev/null && n=$((n + 1))\n" +
            "  done\n" +
            "  echo \"$(date +%s) $n\" > \"$DIR/sleep.last\"\n" +
            "}\n" +
            "\n" +
            "off_since=0\n" +
            "killed=0\n" +
            "while [ -f \"$DIR/sleep.enabled\" ]; do\n" +
            "  DELAY=$(cat \"$DIR/sleep.delay\" 2>/dev/null); [ -n \"$DELAY\" ] || DELAY=60\n" +
            "  POLL=$(cat \"$DIR/sleep.poll\" 2>/dev/null); [ -n \"$POLL\" ] || POLL=5\n" +
            "  W=$(dumpsys power 2>/dev/null | grep -m 1 'mWakefulness=')\n" +
            "  case \"$W\" in\n" +
            "    *Asleep*|*Dozing*)\n" +
            "      now=$(date +%s)\n" +
            "      [ \"$off_since\" -eq 0 ] && off_since=$now\n" +
            "      if [ \"$killed\" -eq 0 ] && [ $((now - off_since)) -ge \"$DELAY\" ]; then\n" +
            "        kill_apps\n" +
            "        killed=1\n" +
            "      fi\n" +
            "      ;;\n" +
            "    *)\n" +
            "      off_since=0\n" +
            "      killed=0\n" +
            "      ;;\n" +
            "  esac\n" +
            "  sleep \"$POLL\"\n" +
            "done\n" +
            "rm -f \"$PIDF\"\n";
}
