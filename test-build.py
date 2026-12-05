"""Build a same-signature instrumentation APK; never include this in a public release."""
from pathlib import Path
import os, subprocess, zipfile
from build import ROOT, run
bt=ROOT/'tools/build-tools/android-15';android=ROOT/'tools/platform/android-35/android.jar'
jdk=Path(os.environ['JAVA_HOME'])/'bin'
out=ROOT/'build/tests';out.mkdir(parents=True,exist_ok=True)
for folder in ['classes','dex']:(out/folder).mkdir(exist_ok=True)
run([bt/'aapt2.exe','link','-o',out/'resources.apk','-I',android,'--manifest',ROOT/'tests/AndroidManifest.xml'])
run([jdk/'javac.exe','--release','8','-encoding','UTF-8','-cp',str(android.relative_to(ROOT))+';build/classes.jar','-d',out/'classes']+list((ROOT/'tests').glob('*.java')))
with zipfile.ZipFile(out/'classes.jar','w',zipfile.ZIP_DEFLATED) as z:
 for p in sorted((out/'classes').rglob('*.class')):z.write(p,p.relative_to(out/'classes').as_posix())
run([jdk/'java.exe','-cp',bt/'lib/d8.jar','com.android.tools.r8.D8','--min-api','28','--lib',android,'--classpath',ROOT/'build/classes.jar','--output',out/'dex',out/'classes.jar'])
import shutil
shutil.copyfile(out/'resources.apk',out/'unsigned.apk')
with zipfile.ZipFile(out/'unsigned.apk','a',zipfile.ZIP_DEFLATED) as z:z.write(out/'dex/classes.dex','classes.dex')
run([bt/'zipalign.exe','-f','4',out/'unsigned.apk',out/'aligned.apk'])
env=os.environ.copy();env['LOCALPREVIEW_SIGNING_PASS']=(ROOT/'signing/password.txt').read_text().strip()
run([jdk/'java.exe','-jar',bt/'lib/apksigner.jar','sign','--ks',ROOT/'signing/release.p12','--ks-key-alias','release','--ks-pass','env:LOCALPREVIEW_SIGNING_PASS','--out',out/'tests.apk',out/'aligned.apk'],env=env)
print('Instrumentation APK ready (not for distribution)')
