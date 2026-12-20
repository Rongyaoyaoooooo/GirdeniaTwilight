import gzip,struct,sys
from pathlib import Path
from PIL import Image
import numpy as np
def pack(r,f):
 b=gzip.decompress((r/(f+'.pack.gz')).read_bytes())
 for i in range(struct.unpack_from('>I',b,4)[0]):
  n,o,s,_=struct.unpack_from('>4I',b,16+i*16)
  yield b[n:b.index(0,n)].decode().split('/')[-1].split('.')[0],b[o:o+s]
def decode(b):
 _,w,h,_,_,fmt,*_,tile,sw,align,pitch=struct.unpack_from('>16I',b,64)
 assert fmt in (26,8) and tile==4
 i=32
 while struct.unpack_from('>I',b,i+16)[0]!=12:i+=32+struct.unpack_from('>I',b,i+20)[0]
 y,x=np.indices((h,w),dtype='int32')
 bank=((y>>5)&1)^((y>>3)&2)^((x>>3)&3)
 pipe=((x^y)>>3)&1
 if fmt==8:
  macro=(y//16)*(pitch//32)+x//32
  addr=(macro//2)*1024+((bank*2+pipe)^((sw>>8)&7))*128+(macro%2)*64+(x&7)+8*(y&7)
  v=np.frombuffer(b[i+32:],dtype='<u2')[addr].astype(np.uint32)
  return Image.fromarray(np.stack([(v&31)*255//31,((v>>5)&63)*255//63,(v>>11)*255//31],axis=-1).astype('uint8'))
 pixel=(x&3)|((y&1)<<2)|((x&4)<<1)|((y&6)<<3)
 addr=((y//16)*(pitch//32)+x//32)*512+(((bank*2+pipe)^((sw>>8)&7))*64)+pixel
 return Image.fromarray(np.frombuffer(b[i+32:],dtype=np.uint8).reshape(-1,4)[addr])
def labels(root):
 data=gzip.decompress((root/'rubyres.pack.gz').read_bytes())
 y,x=np.indices((512,512))
 pipe=((y>>3)^(x>>3))&1
 bank=(((y>>5)^(x>>3))&1)|((((y>>4)^(x>>4))&1)<<1)
 off=(x&7)+((y&2)<<2)+((y&1)<<4)+((y&4)<<3)+((x//32)+16*(y//16))*64
 idx=(bank<<9)|(pipe<<8)|(off&255)|((off>>8)<<11)
 i=8192+32
 pages=[]
 while i<len(data)-32:
  assert data[i:i+4]==b'BLK{'
  kind,n=struct.unpack_from('>II',data,i+16)
  if kind==12:
   assert n==512**2
   pages.append(np.frombuffer(data,np.uint8,n,i+32)[idx])
  i+=32+n
 return np.asarray(pages)[:,:480,:480].reshape(-1,10,48,10,48).transpose(0,1,3,2,4).reshape(-1,48,48)
