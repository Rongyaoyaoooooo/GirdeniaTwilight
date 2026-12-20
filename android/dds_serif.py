"""Rebuild the Chinese dialogue atlas from a verified slot list and a local variable font."""
from pathlib import Path
import gzip,struct,sys
import numpy as np
from PIL import Image,ImageDraw,ImageFont

root,ttf,table,out=map(Path,sys.argv[1:])
assert root.resolve()!=out.resolve()
chars=table.read_text(encoding='utf-8-sig').strip()
assert len(chars)==2335
font=ImageFont.truetype(str(ttf),41)
font.set_variation_by_axes([630])
name='res/Fontjp/fontres.pack'
data=bytearray(gzip.decompress((root/(name+'.gz')).read_bytes()))
y,x=np.indices((512,512))
pipe=((y>>3)^(x>>3))&1
bank=(((y>>5)^(x>>3))&1)|((((y>>4)^(x>>4))&1)<<1)
off=(x&7)+((y&2)<<2)+((y&1)<<4)+((y&4)<<3)+((x//32)+16*(y//16))*64
idx=(bank<<9)|(pipe<<8)|(off&255)|((off>>8)<<11)
assert len(np.unique(idx))==512**2
i=8192+32
pages=[]
while i<len(data)-32:
 assert data[i:i+4]==b'BLK{'
 kind,n=struct.unpack_from('>II',data,i+16)
 if kind==12:
  assert n==512**2
  pages.append(np.frombuffer(data,np.uint8,n,i+32))
 i+=32+n
assert len(pages)==26
for t,char in enumerate(chars,264):
 im=Image.new('L',(48,48))
 ImageDraw.Draw(im).text((24,41),char,font=font,fill=255,anchor='ms')
 l,u,r,d=im.getbbox()
 assert l>0 and u>0 and r<48 and d<48,(t,char,im.getbbox())
 x=t%10*48;y=t//10%10*48
 pages[t//100][idx[y:y+48,x:x+48]]=np.asarray(im)
new=gzip.compress(data,compresslevel=9,mtime=0)
sizes=(root/'FileSizeList.txt').read_bytes().split(b'\0')
dec=(root/'DecompressedSizeList.txt').read_bytes().split(b'\0')
sizes[sizes.index((name+'.gz').encode())+1]=str(len(new)).encode()
j=dec.index(('./DVDRoot/'+name).encode())
assert int(dec[j-2])==len(data)
dec[j-3]=str(len(new)).encode()
dec[j-1]=f'{100-100*len(new)/len(data):.1f}%'.encode()
(out/name).parent.mkdir(exist_ok=True,parents=True)
(out/(name+'.gz')).write_bytes(new)
(out/'FileSizeList.txt').write_bytes(b'\0'.join(sizes))
(out/'DecompressedSizeList.txt').write_bytes(b'\0'.join(dec))
print(len(new),len(data))
