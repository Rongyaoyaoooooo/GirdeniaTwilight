import gzip,struct,sys
from pathlib import Path
from PIL import Image
import numpy as np
game,out,font=map(Path,sys.argv[1:4])
out.mkdir(exist_ok=True)
icon_dir=out.parent/'entry/res/drawable-nodpi'
icon_dir.mkdir(parents=True,exist_ok=True)
Image.open(game/'meta/iconTex.tga').convert('RGB').save(icon_dir/'twilight.png')
r=game/'content/res/Layout'
# Use the original crest over the lower stonework of the boot painting.
from banner.textures import pack as object_pack, decode as object_decode
crest=next(object_decode(b) for _,b in object_pack(game/'content/res/Object','Title') if b[:4]==b'Gfx2')
crest=crest.crop(crest.getbbox())
crest.thumbnail((690,475),Image.Resampling.LANCZOS)
crest.save(out/'twilight_crest.png')
boot=Image.open(game/'meta/bootTvTex.tga').convert('RGB')
w,h=boot.size
boot.crop((0,int(.746*h),w,h)).resize((1200,172),Image.Resampling.LANCZOS).save(out/'stone.jpg',quality=95)
def pack(f):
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
for n,b in pack("saveres"):
 if n in ['back1','itembg','heart','infobg','number1','number2','number3','ni_mastersword_48','ni_kinotate_48','ni_magicarmor_48','ni_zouranofuku_48','ni_hairianotate_48','im_kinobou_48','tt_itumonofuku_s3tc','tt_kokirinoken_s3_tc','ttdelunotate_s3_tc',]:
  decode(b).save(out/(n+'.png'))

r=game/'content/res/LayoutRevo'
for n,b in pack("main2DR"):
 if n=='tt_rupy_green_icon2':decode(b).save(out/'rupee.png')
for n,b in pack('clctresR'):
 if n in ('backdrop_tl','backdrop_tr','backdrop_bl','backdrop_br'):
  decode(b).save(out/(n+'.png'))
# Optional full-size frame from the user's opening sequence.
if len(sys.argv)>4:
 import shutil
 shutil.copyfile(sys.argv[4],out/'sunset.png')

from fontTools.ttLib import TTFont
from fontTools import subset
from fontTools.varLib.instancer import instantiateVariableFont
face=TTFont(font)
sub=subset.Subsetter()
sub.populate(text='按任意键或触屏开始返回旅程记录一二三新！生命卢比装备收藏无法读取0123456789')
sub.subset(face)
instantiateVariableFont(face,{'wght':650},inplace=True)
face.save(out/'front.ttf')
# Japanese v81 Chinese overlay, heading atlas. Verified against 收藏品
# (2555,1752,2160) and the menu's own 旅程记录 glyphs.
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
glyphs=labels(game/'content/res/Fontjp')
assert len(glyphs)==2600
names='旅程记录一二三新！无法读取0123456789按任意键或触屏开始返回'
indices=[2364,2001,1163,630,339,2069,1310,1691,1,2559,2226,1217,1459,*range(16,26),299,2076,316,1429,294,1676,2498,623,1341,2206,533]
assert len(names)==len(indices)
alpha=np.hstack(glyphs[indices])
Image.fromarray(np.stack([np.full_like(alpha,255),alpha],axis=-1),'LA').save(out/'record.png')
