"""Generate a private DDS shoulder overlay from an untouched game content folder."""
from pathlib import Path
import gzip, struct, sys
import oead

root, out = map(Path, sys.argv[1:])
if out.resolve()==root.resolve() or out.exists() and any(out.iterdir()):
    raise SystemExit("Choose a new output folder")
sizes=(root/'FileSizeList.txt').read_bytes().split(b'\0')
def write(name,data):
    p=out/name
    p.parent.mkdir(exist_ok=True,parents=True)
    p.write_bytes(data)
    sizes[sizes.index(name.encode())+1]=str(len(data)).encode()

name='res/LayoutRevo/main2DR.pack.gz'
b=bytearray(gzip.decompress((root/name).read_bytes()))
assert b[:4]==b'TMPK'
entries={}
for i in range(struct.unpack_from('>I',b,4)[0]):
    n,o,s,_=struct.unpack_from('>4I',b,16+i*16)
    entries[b[n:b.index(0,n)].decode().split('/')[-1]]=slice(o,o+s)
for index in ('00','01'):
    a,z=(entries[f'tr_{key}_btn_{index}.bti.gtx'] for key in ('l','zl'))
    assert len(b[a])==len(b[z]) and b[a][:4]==b[z][:4]==b'Gfx2'
    b[a],b[z]=b[z],b[a]
data=gzip.compress(b,mtime=0)
write(name,data)
dec=(root/'DecompressedSizeList.txt').read_bytes().split(b'\0')
i=dec.index(b'./DVDRoot/res/LayoutRevo/main2DR.pack')
assert int(dec[i-2])==len(b)
dec[i-3]=str(len(data)).encode()
dec[i-1]=f'{100-100*len(data)/len(b):.1f}%'.encode()
(out/'DecompressedSizeList.txt').write_bytes(b'\0'.join(dec))

l,zl=bytes.fromhex('1a0500000d'),bytes.fromhex('1a05070006')
counts=[0,0]
for p in sorted((root/'res/Msgjp').glob('bmgres*.arc')):
    arc=bytearray(oead.yaz0.decompress(p.read_bytes()))
    start=arc.find(b'MESGbmg1')
    if start<0: continue
    inf=arc.index(b'INF1',start)
    dat=arc.index(b'DAT1',inf)
    end=dat+struct.unpack_from('>I',arc,dat+4)[0]
    count,step=struct.unpack_from('>HH',arc,inf+8)
    changed=set()
    for t in range(count):
        j=dat+8+struct.unpack_from('>I',arc,inf+16+t*step)[0]
        # The Chinese BFN maps CP932 梱 to 请. Keep DAT1 offsets unchanged.
        mid=struct.unpack_from(">H",arc,inf+20+t*step)[0]
        labels={320: ("梱看Wii U GamePad","梱看下屏"),4041: ("梱看斤溝屏幕","梱看上屏")}
        if p.name=="bmgres.arc" and mid in labels:
            old,new=(v.encode("cp932") for v in labels[mid])
            assert arc[j:j+len(old)+1]==old+b"\0"
            arc[j:j+len(old)]=new.ljust(len(old),b"\0")
            changed.add(j)
        while j<end and arc[j]:
            if arc[j]!=26:
                j+=1
                continue
            n=arc[j+1]
            assert n>=2 and j+n<=end
            code=arc[j:j+n]
            if j not in changed and code in (l,zl):
                changed.add(j)
                counts[code==zl]+=1
                arc[j:j+n]=zl if code==l else l
            j+=n
    if changed:
        data=bytes(oead.yaz0.compress(bytes(arc)))
        assert bytes(oead.yaz0.decompress(data))==arc
        write(p.relative_to(root).as_posix(),data)
(out/'FileSizeList.txt').write_bytes(b'\0'.join(sizes))
print('L, ZL:',counts)
