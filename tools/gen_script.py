#!/usr/bin/env python3
"""Hasilkan src/com/senza/addons/SleepScript.java dari scripts/sleepd.sh.
Jalankan dari root repo: python3 tools/gen_script.py"""
src = open('scripts/sleepd.sh').read()
lines = src.split('\n')
if lines and lines[-1] == '':
    lines = lines[:-1]
esc = lambda l: l.replace('\\', '\\\\').replace('"', '\\"')
body = ' +\n'.join('            "%s\\n"' % esc(l) for l in lines)
open('src/com/senza/addons/SleepScript.java', 'w').write(
    'package com.senza.addons;\n\n'
    '/** DIHASILKAN dari scripts/sleepd.sh (jangan edit manual; ubah file .sh lalu generate ulang). */\n'
    'final class SleepScript {\n    private SleepScript() {}\n\n'
    '    static final String SOURCE =\n' + body + ';\n}\n')
print(len(lines), 'baris')
