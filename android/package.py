from pathlib import Path
import os,sys,subprocess,zipfile
root=Path(__file__).resolve().parent
work,bt,jar=map(lambda p:Path(p).resolve(),sys.argv[1:4])
os.chdir(work)
def run(*args):subprocess.run(list(map(str,args)),check=True)
if not all((work/'front'/name).is_file() for name in ('front.ttf','record.png','backdrop_br.png','rupee.png')):
 raise SystemExit('Run android/front_assets.py <game> <work>/front <SourceHanSerifSC-VF.ttf> first')
classes=work/'classes'
classes.mkdir(exist_ok=True)
src=work/'SDL3-3.4.18/android-project/app/src/main/java'
run(bt/'aapt2.exe','compile','--dir','entry/res','-o','entry-res.zip')
run(bt/'aapt2.exe','link','-I',jar,'--min-sdk-version',33,'--target-sdk-version',35,'--version-code',38,'--version-name','0.1.0-dds38','--manifest',root/'AndroidManifest.xml','-o','base.apk','entry-res.zip')
run('javac','--release',17,'-encoding','UTF-8','-cp',jar,'-d',classes,*src.rglob('*.java'),*root.glob('*.java'))
run('jar','cf','classes.jar','-C',classes,'.')
run('java','-cp',bt/'lib/d8.jar','com.android.tools.r8.D8','--min-api',33,'--lib',jar,'--output','dex.zip','classes.jar')
if '--java-only' in sys.argv:sys.exit()
with zipfile.ZipFile('base.apk','a',zipfile.ZIP_DEFLATED,compresslevel=1) as z:
 with zipfile.ZipFile('dex.zip') as dex:z.writestr('classes.dex',dex.read('classes.dex'))
 for asset in (work/'front').glob('*'):
  if asset.name=='record.ttf' or asset.stem.startswith('digit'):continue
  if asset.suffix in ('.png','.ttf','.jpg'):z.write(asset,'assets/'+asset.name)
 for lib in ['libSDL3.so','libmain.so']:
  p,=list(Path('build').rglob(lib))
  run(work/'ndk/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strip.exe','--strip-unneeded','-o',lib,p)
  z.write(lib,'lib/arm64-v8a/'+lib)
run(bt/'zipalign.exe','-f','4','base.apk','Twilight.apk')
if not Path('local.jks').exists():
 run('keytool','-genkeypair','-keystore','local.jks','-alias','local','-storepass','android','-keypass','android','-dname','CN=Local Test','-keyalg','RSA','-validity',3650)
for cmd in [['sign','--ks','local.jks','--ks-pass','pass:android'],['verify']]:
 run('java','-jar',bt/'lib/apksigner.jar',*cmd,'Twilight.apk')
