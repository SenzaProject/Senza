#!/usr/bin/env python3
"""Patch TranSettings.apk untuk Senza Addon's (TIDAK menandatangani APK).

  python3 patch_apk.py TranSettings.apk out.apk [classes5.dex]

Yang dilakukan:
  1. Menu "Senza Addon's": hapus atribut ikon (jika masih ada).
  2. Tambah <receiver com.senza.addons.BootReceiver> (BOOT_COMPLETED), jika belum ada.
  3. Jika classes5.dex diberikan: ganti classes5.dex di APK.
Receiver HANYA aman dipakai bersama classes5.dex yang berisi BootReceiver (build Tahap 5+).
Isi APK lain tidak disentuh; alignment resources.arsc dan .so dijaga.
"""
import struct, sys, zipfile

RECEIVER_CLASS = 'com.senza.addons.BootReceiver'
ACTIVITY_CLASS = 'com.senza.addons.SenzaAddonsActivity'
BOOT = 'android.intent.action.BOOT_COMPLETED'
ANDROID_NS = 'http://schemas.android.com/apk/res/android'
NONE = 0xFFFFFFFF


class Pool:
    def __init__(self, d):
        (self.t, self.hs, self.size, self.count, self.stylecount, self.flags,
         self.sstart, self.ststart) = struct.unpack('<HHIIIIII', d[8:36])
        assert self.stylecount == 0, 'string pool ber-style tidak didukung'
        self.utf8 = bool(self.flags & 0x100)
        assert not self.utf8, 'hanya string pool UTF-16 yang didukung'
        offs = struct.unpack('<%dI' % self.count, d[36:36 + 4 * self.count])
        base = 8 + self.sstart
        self.raw = []
        for o in offs:
            p = base + o
            n = struct.unpack('<H', d[p:p + 2])[0]
            q = p + 2
            if n & 0x8000:
                n = ((n & 0x7fff) << 16) | struct.unpack('<H', d[q:q + 2])[0]
                q += 2
            self.raw.append(d[p:q + 2 * n + 2])
        self.end = 8 + self.size

    def text(self, i):
        r = self.raw[i]
        n = struct.unpack('<H', r[:2])[0]
        return r[2:2 + 2 * n].decode('utf-16-le', 'replace')

    def find(self, s):
        for i in range(self.count):
            if self.text(i) == s:
                return i
        return None

    def add(self, s):
        b = s.encode('utf-16-le')
        self.raw.append(struct.pack('<H', len(s)) + b + b'\0\0')
        self.count += 1
        return self.count - 1

    def build(self):
        offs, blob = [], b''
        for r in self.raw:
            offs.append(len(blob))
            blob += r
        while len(blob) % 4:
            blob += b'\0'
        sstart = 28 + 4 * self.count
        size = sstart + len(blob)
        head = struct.pack('<HHIIIIII', 0x0001, 28, size, self.count, 0, 0, sstart, 0)
        return head + struct.pack('<%dI' % self.count, *offs) + blob


def elements(d, pool, start):
    """Iterasi chunk XML: (offset, type, size, name, attrs[(attrname, raw, type, data)])"""
    p = start
    while p < len(d):
        ty, hs, sz = struct.unpack('<HHI', d[p:p + 8])
        info = None
        if ty == 0x0102:
            ns, name, aoff, asz, ac = struct.unpack('<IIHHH', d[p + 16:p + 30])
            ats = []
            for i in range(ac):
                o = p + 16 + aoff + i * asz
                ans, an, raw, vs, r0, vt, vd = struct.unpack('<IIIHBBI', d[o:o + 20])
                ats.append((pool.text(an), raw, vt, vd))
            info = (pool.text(name), ats)
        elif ty == 0x0103:
            ns, name = struct.unpack('<II', d[p + 16:p + 24])
            info = (pool.text(name), None)
        yield p, ty, sz, info
        p += sz


def start_tag(name, attrs):
    """attrs: [(ns, nameidx, raw, vtype, vdata)]"""
    size = 36 + 20 * len(attrs)
    b = struct.pack('<HHIII', 0x0102, 16, size, 0, NONE)
    b += struct.pack('<IIHHHHHH', NONE, name, 20, 20, len(attrs), 0, 0, 0)
    for ns, an, raw, vt, vd in attrs:
        b += struct.pack('<IIIHBBI', ns, an, raw, 8, 0, vt, vd)
    return b


def end_tag(name):
    return struct.pack('<HHIII', 0x0103, 16, 24, 0, NONE) + struct.pack('<II', NONE, name)


def patch_manifest(m):
    m = bytes(m)
    pool = Pool(m)
    rest = m[pool.end:]
    changed = []

    # --- 1. hapus ikon pada activity Senza ---
    icon_i = pool.find('icon')
    if icon_i is not None:
        for p, ty, sz, info in elements(m, pool, pool.end):
            if ty != 0x0102 or info[0] != 'activity':
                continue
            names = [a for a in info[1] if a[0] == 'name' and a[1] != NONE]
            if names and pool.text(names[0][1]) == ACTIVITY_CLASS:
                ns, name, aoff, asz, ac = struct.unpack('<IIHHH', m[p + 16:p + 30])
                idx = [i for i, a in enumerate(info[1]) if a[0] == 'icon']
                if idx:
                    i = idx[0]
                    o = p + 16 + aoff + i * asz
                    b = bytearray(m)
                    del b[o:o + asz]
                    struct.pack_into('<H', b, p + 28, ac - 1)
                    struct.pack_into('<I', b, p + 4, sz - asz)
                    for k in (30, 32, 34):
                        v = struct.unpack('<H', b[p + k:p + k + 2])[0]
                        if v > i + 1:
                            struct.pack_into('<H', b, p + k, v - 1)
                        elif v == i + 1:
                            struct.pack_into('<H', b, p + k, 0)
                    m = bytes(b)
                    changed.append('ikon menu dihapus')
                break
    pool = Pool(m)
    rest = m[pool.end:]

    # --- 2. tambah receiver ---
    if pool.find(RECEIVER_CLASS) is None:
        need = {}
        for k in ('receiver', 'intent-filter', 'action', 'name', 'exported', ANDROID_NS, BOOT):
            i = pool.find(k)
            if i is None:
                raise SystemExit('String wajib tidak ada di manifest: ' + k)
            need[k] = i
        cls = pool.add(RECEIVER_CLASS)
        ns = need[ANDROID_NS]
        nameattr = lambda v: (ns, need['name'], v, 3, v)
        block = (
            start_tag(need['receiver'], [nameattr(cls), (ns, need['exported'], NONE, 0x12, 0)])
            + start_tag(need['intent-filter'], [])
            + start_tag(need['action'], [nameattr(need[BOOT])])
            + end_tag(need['action'])
            + end_tag(need['intent-filter'])
            + end_tag(need['receiver'])
        )
        newpool = pool.build()
        # sisipkan sebelum </application>
        body_start = len(newpool) + 8
        tmp = m[:8] + newpool + rest
        pool2 = Pool(tmp)
        pos = None
        for p, ty, sz, info in elements(tmp, pool2, pool2.end):
            if ty == 0x0103 and info[0] == 'application':
                pos = p
        assert pos is not None, '</application> tidak ditemukan'
        tmp = tmp[:pos] + block + tmp[pos:]
        tmp = bytearray(tmp)
        struct.pack_into('<I', tmp, 4, len(tmp))
        m = bytes(tmp)
        changed.append('receiver BootReceiver ditambahkan')
    return m, changed


def validate(m):
    pool = Pool(m)
    assert struct.unpack('<I', m[4:8])[0] == len(m), 'ukuran file salah'
    depth = 0
    n = 0
    for p, ty, sz, info in elements(m, pool, pool.end):
        assert sz >= 8 and p + sz <= len(m), 'chunk rusak'
        if ty == 0x0102:
            depth += 1
        elif ty == 0x0103:
            depth -= 1
        n += 1
    assert depth == 0, 'tag tidak seimbang'
    return n


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    src, dst = sys.argv[1], sys.argv[2]
    dex = open(sys.argv[3], 'rb').read() if len(sys.argv) > 3 else None
    if dex is not None and dex[:4] != b'dex\n':
        sys.exit('Bukan file dex yang valid')
    zin = zipfile.ZipFile(src)
    m, changed = patch_manifest(zin.read('AndroidManifest.xml'))
    validate(m)
    print('manifest:', ', '.join(changed) if changed else 'sudah up-to-date')
    if any('receiver' in c for c in changed) and dex is None:
        print('PERINGATAN: receiver ditambahkan tanpa classes5.dex baru. Jangan pasang APK ini sebelum '
              'classes5.dex Tahap 5 disisipkan, atau Settings crash saat boot.')
    zout = zipfile.ZipFile(dst, 'w')
    for zi in zin.infolist():
        data = zin.read(zi.filename)
        if zi.filename == 'AndroidManifest.xml':
            data = m
        elif zi.filename == 'classes5.dex' and dex is not None:
            data = dex
        n = zipfile.ZipInfo(zi.filename, date_time=zi.date_time)
        n.external_attr = zi.external_attr
        n.create_system = zi.create_system
        if zi.compress_type == 0:
            n.compress_type = zipfile.ZIP_STORED
            al = 4096 if zi.filename.endswith('.so') else 4
            n.extra = b'\0' * ((-(zout.fp.tell() + 30 + len(zi.filename.encode()))) % al)
        else:
            n.compress_type = zipfile.ZIP_DEFLATED
        zout.writestr(n, data)
    zout.close()
    print('selesai ->', dst, '(belum ditandatangani)')


if __name__ == '__main__':
    main()
