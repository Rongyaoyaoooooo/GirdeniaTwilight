"""Prepare the user's v81 overlay, title, icon and sound in an external build directory."""
import sys,struct,gzip
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter
import numpy as np
from textures import pack, decode, labels
game=Path(sys.argv[1])
obj=game/'content/res/Object'
crest=next(decode(b) for n,b in pack(obj,'Title') if b[:4]==b'Gfx2')
boot=Image.new("RGB",(1920,1080))
for n,b in pack(obj,'LogoUs'):
    if b[:4]==b'Gfx2':
        boot.paste(decode(b),(960*int(n.endswith("R")),540*int(n[-2]=="B")))
# Separate the red lettering and both inscriptions from the tiled boot illustration.
box=(488,366,1456,756)
face=boot.crop(box).convert('RGBA')
y,x=np.indices((390,968))
x=(x+488)*.45
y=(y+366)*.45
r,g,b=np.asarray(face.convert("RGB")).astype(float).transpose(2,0,1)
mask=Image.new('L',face.size)
outline=ImageDraw.Draw(mask)
for pts in [
 [(17,104),(54,8),(332,8),(107,342),(260,342),(335,283),(310,297),(292,362),(23,362),(250,36),(104,36)],
 [(300,53),(455,53),(455,150),(447,156),(418,75),(375,75),(375,168),(405,168),(425,130),(435,133),(425,221),(405,185),(375,185),(375,282),(425,282),(418,274),(448,188),(465,188),(455,195),(455,298),(314,298),(325,278),(325,82)],
 [(452,53),(561,53),(526,77),(526,282),(556,282),(578,186),(595,186),(586,196),(586,298),(455,298),(472,277),(472,75)],
 [(574,60),(583,53),(654,53),(690,58),(716,72),(736,94),(752,121),(759,162),(757,207),(747,241),(731,266),(706,286),(668,298),(586,298),(603,277),(603,83)],
 [(764,61),(767,53),(844,53),(837,60),(894,277),(931,298),(813,298),(837,279),(826,218),(783,218),(766,282),(799,298),(703,303),(737,276),(789,81)]]:
    outline.polygon(pts,255)
outline.polygon([(653,75),(663,79),(682,99),(695,129),(700,173),(695,224),(681,258),(654,283)],0)
outline.polygon([(787,201),(810,126),(822,201)],0)
for region,ink in [((x>385)&(x<598)&(y>168)&(y<183),np.minimum(r,g)),
                   ((x>373)&(x<588)&(y>315)&(y<338),b),
                   ((x>593)&(x<650)&(y>308)&(y<336),r)]:
    mask=Image.fromarray(np.where(region,np.clip((ink-135)*2.9,0,255),np.asarray(mask)).astype('uint8'))
face.putalpha(mask)
def outlined(image,n):
    shadow=Image.new('RGBA',image.size,(21,12,14,0))
    shadow.putalpha(image.getchannel('A').filter(ImageFilter.MaxFilter(n)))
    return Image.alpha_composite(shadow,image)
hd=outlined(face.crop((825,315,960,385)),9)
face=outlined(face,11)
atlas=Image.new('RGBA',(1024,1024))
crest=crest.crop(crest.getbbox()).resize((853,586),Image.Resampling.LANCZOS)
atlas.paste(crest,(0,0))
atlas.paste(face,(0,602))
draw=ImageDraw.Draw(atlas)
for i,col in enumerate([(254,193,76),(89,241,211)]):
    a=Image.new("RGBA",(76,76))
    d=ImageDraw.Draw(a)
    d.rectangle((22,22,53,53),fill=(*col,185))
    a=a.filter(ImageFilter.GaussianBlur(9))
    ImageDraw.Draw(a).rectangle((26,26,49,49),fill=(*col,255))
    atlas.paste(a,(900,80*i))
atlas.paste((0,0,0,0),(0,0,1024,1024),atlas.getchannel('A').point(lambda a:255 if a<8 else 0))
small=atlas.resize((676,676),Image.Resampling.LANCZOS)
atlas=Image.new('RGBA',(1024,1024))
atlas.paste(small)
atlas.save("atlas.png")
glyphs=labels(game/'content/res/Fontjp')
cap=Image.new('RGBA',(512,64))
for j,k in enumerate([1241,589,1331,320,1209,462,1210,1101,1458]):
    a=Image.fromarray(glyphs[k])
    u=11+45*j+14*(j>=5)
    cap.paste((22,20,22,255),(u,8,u+48,56),a.filter(ImageFilter.MaxFilter(5)))
    ink=Image.new("RGB",(48,48))
    for row in range(48):ImageDraw.Draw(ink).line((0,row,47,row),fill=(255,255-row,255-row*2))
    cap.paste(ink,(u,8),a)
cap.alpha_composite(hd.resize((69,36),Image.Resampling.LANCZOS),(438,14))
cap.save("caption.png")
icon=Image.open(game/'meta/iconTex.tga').convert('RGB')
res=Path('res/drawable-nodpi')
res.mkdir(exist_ok=True,parents=True)
icon.save(res/'twilight.png')
for size in (24,48):icon.resize((size,size),Image.Resampling.LANCZOS).save(f'icon{size}.png')
pcm=np.fromfile(game/'meta/bootSound.btsnd',dtype='>i2',offset=8).reshape(-1,4).mean(1)[:105600]
pcm[:480]*=np.linspace(0,1,480)
pcm[-21600:]*=np.linspace(1,0,21600)
(pcm*(29700/max(1,abs(pcm).max()))).astype('<i2').tofile('sound.raw')
