#!/usr/bin/env python3
"""Ganti classes5.dex di dalam TranSettings.apk (tanpa tanda tangan, alignment dijaga).
Pakai: python3 inject_dex.py TranSettings.apk classes5.dex output.apk"""
import sys, zipfile

src, dex, dst = sys.argv[1:4]
zin = zipfile.ZipFile(src)
new = open(dex, 'rb').read()
if new[:4] != b'dex\n':
    sys.exit('Bukan file dex yang valid')
zout = zipfile.ZipFile(dst, 'w')
seen = False
for zi in zin.infolist():
    data = zin.read(zi.filename)
    if zi.filename == 'classes5.dex':
        data = new
        seen = True
    n = zipfile.ZipInfo(zi.filename, date_time=zi.date_time)
    n.external_attr = zi.external_attr
    n.create_system = zi.create_system
    if zi.compress_type == 0:
        n.compress_type = zipfile.ZIP_STORED
        al = 4096 if zi.filename.endswith('.so') else 4
        pad = (-(zout.fp.tell() + 30 + len(zi.filename.encode()))) % al
        n.extra = b'\0' * pad
    else:
        n.compress_type = zipfile.ZIP_DEFLATED
    zout.writestr(n, data)
if not seen:
    sys.exit('classes5.dex tidak ada di APK sumber')
zout.close()
print('selesai ->', dst)
