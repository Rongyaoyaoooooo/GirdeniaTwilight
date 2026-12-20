"""Build a metadata-only .cci for Thor. No executable or RomFS is embedded."""

from pathlib import Path
import hashlib
import struct

import numpy as np
from PIL import Image
from codec import chunks, compress

if not __debug__:
    raise SystemExit("Use Python with assertions enabled")
cs = chunks(Path("mm21.cci").read_bytes())
assert len(cs[9]) == 71040 and cs[9][5368:5372] == b"IMAG", "Unsupported caption template"
name = "塞尔达传说 黄昏公主 HD"


def put(a, p, fmt, *v):
    struct.pack_into("<" + fmt, a, p, *v)


def pad(a, n):
    return a + bytes(-len(a) % n)


def tiled(v):
    y, x = np.indices((8, 8))
    m = sum((((x >> i) & 1) + 2 * ((y >> i) & 1)) << (2 * i) for i in range(3))
    return (
        v.reshape(len(v) // 8, 8, v.shape[1] // 8, 8)
        .transpose(0, 2, 1, 3)
        .reshape(-1, 64)[:, m.flatten().argsort()]
        .astype("<u2")
        .tobytes()
    )


def texture(file):
    v = (np.array(Image.open(file), dtype="<u2") + 8) // 17
    return tiled((v[:, :, 0] << 12) | (v[:, :, 1] << 8) | (v[:, :, 2] << 4) | v[:, :, 3])


def quad(x, y, z, w, h, u, v, r, s):
    u,v,r,s=[round(a*.66) for a in (u,v,r,s)]
    return [
        [
            x + w * i,
            y + h * j,
            z,
            (u + 0.5 + i * (r - 1)) / 1024,
            1 - (v + 0.5 + (1 - j) * (s - 1)) / 1024,
        ]
        for i, j in [(0, 0), (1, 0), (0, 1), (0, 1), (1, 0), (1, 1)]
    ]


crest=np.array(quad(-9.4,-4.7,-.75,18.8,12.92,0,0,853,586),'<f4')
mesh=np.array(quad(-8.58,-2.15,.86,17.16,6.92,0,602,968,390),'<f4')
def relief(v,depth):
    import cv2
    atlas=np.asarray(Image.open("atlas.png"))
    x,y,z,u,w=map(float,v[0])
    x2,y2,_,u2,w2=map(float,v[-1])
    a,b=round(u*1024-.5),round((1-w2)*1024-.5)
    alpha=atlas[b:round((1-w)*1024+.5),a:round(u2*1024+.5),3]
    paths,_=cv2.findContours((alpha>128).astype('uint8'),cv2.RETR_LIST,cv2.CHAIN_APPROX_SIMPLE)
    vertices=[]
    for path in paths:
        if abs(cv2.contourArea(path))<28:continue
        pts=cv2.approxPolyDP(path,1.4,True).reshape(-1,2)
        for p,q in zip(pts,np.roll(pts,1,axis=0)):
            for (i,j),back in [(p,0),(p,1),(q,0),(q,0),(p,1),(q,1)]:
                vertices.append([x+(x2-x)*i/(alpha.shape[1]-1),y2-(y2-y)*j/(alpha.shape[0]-1),z-depth*back,(a+i+.5)/1024,1-(b+j+.5)/1024])
    rear=v[::-1].copy()
    rear[:,2]-=depth
    return np.concatenate([rear,np.array(vertices,'<f4'),v])
crest=relief(crest,.42)
mesh=relief(mesh,.52)
idx = np.arange(len(mesh), dtype="<u2").tobytes()
c = bytearray(cs[9][:5376])
put(c, 3544, "3f", 0, 2, 0)
put(c, 3592, "3f", 34, 19, 14)
put(c, 3656, "I", 0x1403)
put(c, 3664, "II", len(idx), len(c) - 3668)
c = pad(c + idx, 16)
put(c, 3720, "II", mesh.nbytes, len(c) - 3724)
put(c, 3736, "I", 20)
put(c, 3844, "IIf", 0x1406, 2, 1.0)
c = pad(c + mesh.tobytes(), 128)
put(c, 4196, "II", 1024, 1024)
put(c, 4232, "IIII", 1024, 1024, 2097152, len(c) - 4244)
c = c.replace(b"JPN_JP", b"Common").replace(b"Joker_gamelogo_jp", b"DuskHD_title_main")
c += texture("atlas.png")
put(c, 12, "I", len(c))
put(c, 5372, "I", len(c) - 5368)
# Import rigid bone and two animation track layouts. Only the rig and key structures are referenced.
rig = chunks(Path("land.cci").read_bytes())[0]
assert len(rig) == 294272 and rig[25328:25332] == b"CANM", "Unsupported animation template"
d = bytearray(c[:5368])
o = len(d)
d += bytearray(30840)
for a, b0 in [(460, 504), (17624, 19856), (25328, 30840)]:
    d[o + a : o + b0] = rig[a:b0]
put(d, 100, "II", 1, o + 460 - 104)
put(d, 460, "I", o + 17624 - 460)
put(d, 448, "I", 0x101)
for t, values in [
    (25428, [0, 0.32, -0.32, 0, 0.32, -0.32, 0]),
    (25616, [-1.4, -0.44, 0.05, -0.16, -0.79, -1.5, -1.4]),
]:
    p = o + t
    put(d, p + 60, "ffI", 0, 180, 0x101)
    put(d, p + 84, "ff", 0, 180)
    put(d, p + 100, "f", 1 / 180)
    for i, v in enumerate(values):
        put(d, p + 104 + i * 12, "fff", i * 30, v, 0)
put(d, o + 25328 + 20, "f", 180)
put(d, o + 18288 + 60, "f", 0)
# Reuse the skeletal dictionary for animated objects. Keep all names aligned with the rig.
sk = o + 17624
tree = sk + 28 + struct.unpack_from("<i", d, sk + 28)[0]
ac = len(d)
d.extend(d[o + 25328 : o + 25368])
for i in [8, 12]:
    put(d, ac + i, "i", o + 25328 - ac + struct.unpack_from("<i", d, ac + i)[0])
put(d, o + 500, "i", ac - o - 500)
num = 16
names = [b"Root", b"Title", b"Wolf"] + [("Mote%02d" % i).encode() for i in range(num)]
total = len(names)


# Build matching CGFX Patricia tables for the skeleton and animation.
def dictionary():
    nodes = [[0xFFFFFFFF, 0, 0]]
    keys = [0]

    def side(k, idx):
        return 1 + ((k >> nodes[idx][0]) & 1) if idx else 1

    for raw in names:
        key = int.from_bytes(raw, "little")
        idx = 0
        cur = nodes[0][1]
        while nodes[idx][0] > nodes[cur][0]:
            idx, cur = cur, nodes[cur][side(key, cur)]
        bit = (key ^ keys[cur]).bit_length() - 1
        assert bit >= 0
        idx = 0
        cur = nodes[0][1]
        while nodes[idx][0] > nodes[cur][0] > bit:
            idx, cur = cur, nodes[cur][side(key, cur)]
        new = len(nodes)
        nodes[idx][side(key, idx)] = new
        nodes.append([bit, cur, cur])
        nodes[new][side(key, new)] = new
        keys.append(key)
    for n, k in enumerate(keys[1:]):
        parent = 0
        cur = nodes[0][1]
        while nodes[parent][0] > nodes[cur][0]:
            parent, cur = cur, nodes[cur][side(k, cur)]
        assert cur == n + 1
    return struct.pack("<4sII", b"DICT", 28 + 16 * total, total) + b"".join(
        struct.pack("<IHHII", *node, 0, 0) for node in nodes
    )


tab = dictionary()
put(d, ac + 24, "II", total, 12)
di = len(d)
d += tab
tree = len(d)
d += tab
put(d, sk + 24, "Ii", total, tree - sk - 28)
root = len(d)
put(d, sk + 32, "i", root - sk - 32)
for i in range(total):
    src = 17840 + min(i, 3) * 224
    p = len(d)
    d += rig[src : src + 224]
    put(d, p + 8, "I", i)
    if i:
        put(d, p + 16, "4i", root - p - 16, 0, -248 if i > 1 else 0, 196 if i + 1 < total else 0)
    put(d, p + 56, "3f", 0, 0, 0)
    for offs in (68, 116, 164):
        put(d, p + offs, "12f", 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0)
for i, nm in enumerate(names):
    ent = tree + 28 + i * 16
    bone = root + 224 * i
    put(d, ent + 8, "ii", len(d) - ent - 8, bone - ent - 12)
    put(d, bone, "i", len(d) - bone)
    d += nm + b"\0"
d = pad(d, 4)


def keyframes(track, slot, values):
    ptr = track + 20 + 4 * (slot + int(slot >= 6))
    flags = struct.unpack_from("<I", d, track)[0]
    put(d, track, "I", flags & ~(1 << (16 + slot + int(slot >= 3))))
    put(d, ptr, "I", len(d) - ptr)
    curve = bytearray(d[o + 25428 + 60 : o + 25428 + 104])
    put(curve, 36, "I", len(values))
    for k, v in enumerate(values):
        slope = (
            (values[(k + 1) % (len(values) - 1)] - values[(k - 1) % (len(values) - 1)])
            * (len(values) - 1)
            / 360
        )
        curve += struct.pack(
            "<fff",
            180 * k / (len(values) - 1),
            v,
            slope if abs(slope) < 0.08 and abs(v) > 0.003 else 0,
        )
    d.extend(curve)


for i in range(total):
    ent = di + 28 + i * 16
    nm = tree + 36 + i * 16 + struct.unpack_from("<i", d, tree + 36 + i * 16)[0]
    t = len(d)
    put(d, ent + 8, "ii", nm - ent - 8, t - ent - 12)
    d += bytes(60)
    put(d, t, "IiiII", 0x03FF0000, nm - t - 4, nm - t - 8, 0, 5)
    phi = np.linspace(0, 2*np.pi, 49)
    if i == 0:
        keyframes(t,7,[0,0])
    elif i <= 2:

        keyframes(t,7,0.16*np.cos(phi))
        keyframes(t,4,(.36 if i==2 else .23)*np.sin(phi))
        keyframes(t,5,.02*np.cos(phi))
    else:
        j=i-3
        life=(phi/(2*np.pi)+j*.618)%1
        scale=(.58+.3*np.cos(j*4))*np.sin(np.pi*life)**2
        keyframes(t,0,scale)
        keyframes(t,1,scale)
        keyframes(t,5,.17*np.sin(phi+j))
        keyframes(t,6,(-1 if j%2 else 1)*(6.0+(j*2.37)%6+.45*np.sin(phi+j)))
        keyframes(t,7,-4+12*life)
data=[]
for j in reversed(range(num)):
    data.append(np.array(quad(-.65,-.65,1.4 if j%3 else -.9,1.3,1.3,900,80*(j%3==0),76,76),'<f4'))
data.extend([crest,mesh])

count = len(data)
a = len(d)
d += bytes(count * 8)
put(d, 416, "II", count, a - 420)
put(d, 432, "II", count, a + 4 * count - 436)
for j in range(count):
    m = len(d)
    d += cs[9][2168:2296]
    put(d, a + 4 * j, "I", m - a - 4 * j)
    put(d, m + 24, "IIi", j, 0, 236 - m - 32)
    for k in (12, 112):
        put(d, m + k, "i", 2168 - m + struct.unpack_from("<i", cs[9], 2168 + k)[0])
    s = len(d)
    d += c[3464:3860]
    put(d, a + 4 * count + 4 * j, "I", s - a - 4 * count - 4 * j)
    put(d, s + 12, "i", 3464 - s + struct.unpack_from("<i", cs[9], 3476)[0])
    put(d, s + 160, "I", count - j)
d = pad(d + bytes(8), 128)
pos = len(d) - 8
d[pos:] = b"IMAG" + bytes(4)
put(d, 24, "I", pos - 20)
for j, vtx in enumerate(data):
    s = a + 8 * count + 128 + 524 * j
    indices = np.arange(len(vtx), dtype="<u2").tobytes()
    put(d, s + 200, "II", len(indices), len(d) - s - 204)
    d = pad(d + indices, 16)
    put(d, s + 256, "II", vtx.nbytes, len(d) - s - 260)
    d = pad(d + vtx.tobytes(), 16)
d = pad(d, 128)
put(d, 4244, "I", len(d) - 4244)
d += texture("atlas.png")
put(d, 12, "I", len(d))
put(d, pos + 4, "I", len(d) - pos)
c = d


cap = bytearray(cs[9][:-65536] + texture("caption.png"))
for p in range(5384, 5448, 16):
    x, y, z = struct.unpack_from("<3f", cap, p)
    put(cap, p, "fff", x * 0.84, y - 3.68, 1)
put(cap, 3544, "fff", 0, -6.54, 1)
banner = bytearray(136)
banner[:4] = b"CBMD"
put(banner, 8, "I", 136)
banner += compress(bytes(c))
label = compress(bytes(cap))
for i in range(1, 17):
    put(banner, 8 + i * 4, "I", len(banner))
    banner += label
banner = pad(banner, 128)
put(banner, 132, "I", len(banner))
pcm = Path("sound.raw").read_bytes()
assert 0 < len(pcm) <= 480000 and len(pcm) % 2 == 0
audio = bytearray(128)
put(
    audio,
    0,
    "4sHHIIIHHIIHHII",
    b"CWAV",
    65279,
    64,
    0x2010000,
    160 + len(pcm),
    2,
    0x7000,
    0,
    64,
    64,
    0x7001,
    0,
    128,
    len(pcm) + 32,
)
put(audio, 64, "4s7I", b"INFO", 64, 1, 24000, 0, len(pcm) // 2, 0, 1)
put(audio, 96, "7I", 0x7100, 12, 0x1F00, 24, 0, 0xFFFFFFFF, 0)
audio += b"DATA" + struct.pack("<I", 32 + len(pcm)) + bytes(24) + pcm
banner += audio
assert chunks(banner) == [c] + [cap] * 16
Path("Dusk.banner.bin").write_bytes(banner)
ico = bytearray(0x36C0)
ico[:4] = b"SMDH"
txt = name.encode("utf-16le")
for i in range(16):
    ico[8 + i * 512 : 8 + i * 512 + 384] = txt.ljust(128, b"\0") + txt.ljust(256, b"\0")
put(ico, 0x2018, "I", 0x7FFFFFFF)
put(ico, 0x2028, "I", 1)
for size, p in [(24, 0x2040), (48, 0x24C0)]:
    rgb = np.asarray(Image.open(f"icon{size}.png").convert("RGB"), dtype="<u2")
    a = ((rgb[:, :, 0] >> 3) << 11) | ((rgb[:, :, 1] >> 2) << 5) | (rgb[:, :, 2] >> 3)
    ico[p : p + size * size * 2] = tiled(a)
info = bytearray(0x1600)
part = 0x1000
base = len(info) + 512
table = bytearray(512)
body = bytearray()
tid = 0x000400000F545000
put(info, 256, "4sIQ", b"NCSD", 0, tid)
put(info, 288, "I", 8)
put(info, part + 256, "4sIQ4sIQ", b"NCCH", 0, tid, b"00\x02\0", 0, tid)
info[part + 336 : part + 346] = b"CTR-P-TPHD"
put(info, part + 392, "8B", 0, 0, 0, 1, 1, 3, 0, 4)
put(info, part + 416, "III", 3, 0, 1)
for ix, (key, raw) in enumerate([(b"banner", banner), (b"icon", ico)]):
    put(table, ix * 16, "8sII", key, len(body), len(raw))
    table[480 - 32 * ix : 512 - 32 * ix] = hashlib.sha256(raw).digest()
    body += pad(raw, 512)
info[part + 448 : part + 480] = hashlib.sha256(table).digest()
put(info, part + 420, "I", 1 + len(body) // 512)
total = base + len(body)
for p, n in [(260, total), (292, total - part), (part + 260, total - part)]:
    put(info, p, "I", n // 512)
Path(name + ".cci").write_bytes(info + table + body)
print(total, "bytes in", name + ".cci")
