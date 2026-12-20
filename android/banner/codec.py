"""LZ11 blocks and CBMD layers used by the local menu templates."""

import struct


def unpack(b):
    l = int.from_bytes(b[:4], "little") >> 8
    assert b[0] == 17
    out = bytearray()
    p = 4
    while len(out) < l:
        flags = b[p]
        p += 1
        for i in range(7, -1, -1):
            if len(out) >= l:
                break
            if flags >> i & 1:
                k = b[p] >> 4
                size = 3 if k == 0 else 4 if k == 1 else 2
                w = int.from_bytes(b[p : p + size], "big")
                p += size
                a = (w & 4095) + 1
                z = (w >> 12) + 17 if k == 0 else ((w >> 12) & 65535) + 273 if k == 1 else k + 1
                for _ in range(z):
                    out.append(out[-a])
            else:
                out.append(b[p])
                p += 1
    assert len(out) == l
    return bytes(out)


def chunks(b):
    j = b.index(b"CBMD")
    o = [j + k for k in struct.unpack_from("<32I", b, j + 8) if k]
    return [unpack(b[t:u]) for t, u in zip(o, o[1:])]


def compress(c):
    out = bytearray(struct.pack("<I", 17 + len(c) * 256))
    i = 0
    while i < len(c):
        flag = len(out)
        out.append(0)
        for q in range(7, -1, -1):
            if i == len(c):
                break
            search = i
            best = 2
            p = -1
            for _ in range(80):
                if i + best >= len(c):
                    break
                hit = c.rfind(c[i : i + best + 1], max(0, i - 4096), min(i + best, search + best))
                if hit < 0:
                    break
                search = hit
                z = best + 1
                while i + z < len(c) and z < 65808 and c[hit + z] == c[i + z]:
                    z += 1
                best = z
                p = hit
                if best > 300:
                    break
            if p < 0:
                out.append(c[i])
                i += 1
                continue
            n = 3
            while i + n < len(c) and n < 65808 and c[p + n] == c[i + n]:
                n += 1
            out[flag] |= 1 << q
            k, m = (n - 1, 2) if n <= 16 else (n - 17, 3) if n < 273 else (65536 + n - 273, 4)
            out += ((k << 12) + i - p - 1).to_bytes(m, "big")
            i += n
    assert unpack(out) == c
    return out
