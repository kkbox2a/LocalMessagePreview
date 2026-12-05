"""Dependency-free Android build using official SDK tools and a JDK (17+).

Usage: python build.py [--sdk SDK_ROOT] [--version VERSION] [--code CODE]
The signing directory is private and must never be committed or distributed.
"""
from pathlib import Path
import argparse, hashlib, json, os, re, secrets, shutil, subprocess, sys, zipfile
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent

def run(args, **kwargs):
    # Android Windows tools still use narrow argv for paths; keep workspace paths relative.
    local_prefix = str(ROOT) + os.sep
    normalized = [str(x).replace(local_prefix, '') for x in args]
    subprocess.run(normalized, cwd=ROOT, check=True, **kwargs)

def build():
    parser = argparse.ArgumentParser()
    parser.add_argument('--sdk')
    parser.add_argument('--version')
    parser.add_argument('--code', type=int)
    args = parser.parse_args()
    declared=ET.parse(ROOT/'app/src/main/AndroidManifest.xml').getroot()
    args.version=args.version or declared.get('{http://schemas.android.com/apk/res/android}versionName')
    args.code=args.code or int(declared.get('{http://schemas.android.com/apk/res/android}versionCode'))
    if not re.fullmatch(r'[0-9]{1,6}\.[0-9]{1,6}\.[0-9]{1,6}', args.version) or args.code < 1:
        raise ValueError('Invalid version')
    # Keep the local declaration in sync with the release version for source inspection.
    manifest = (ROOT/'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
    if f'android:versionName="{args.version}"' not in manifest or f'android:versionCode="{args.code}"' not in manifest:
        raise ValueError('Update AndroidManifest.xml versionName/versionCode before building')
    sdk_value=args.sdk or (None if (ROOT/'tools/build-tools/android-15').exists() else os.environ.get('ANDROID_SDK_ROOT') or os.environ.get('ANDROID_HOME'))
    sdk = Path(sdk_value) if sdk_value else None
    bt = sdk/'build-tools/35.0.0' if sdk else ROOT/'tools/build-tools/android-15'
    android = sdk/'platforms/android-35/android.jar' if sdk else ROOT/'tools/platform/android-35/android.jar'
    java_home = Path(os.environ['JAVA_HOME']) if os.environ.get('JAVA_HOME') else None
    def java_tool(name):
        suffix = '.exe' if os.name == 'nt' else ''
        return java_home/'bin'/(name+suffix) if java_home else name
    aapt = bt/('aapt2.exe' if os.name == 'nt' else 'aapt2')
    align = bt/('zipalign.exe' if os.name == 'nt' else 'zipalign')
    out = ROOT/'build'; out.mkdir(exist_ok=True)
    for name in ('classes','generated','dex'):
        folder=out/name
        if folder.exists(): shutil.rmtree(folder)
        folder.mkdir()
    # aapt2 can append to an existing compiled ZIP; remove stale resources from older builds.
    for name in ('resources.zip','resources.apk','unsigned.apk','aligned.apk','classes.jar'):
        (out/name).unlink(missing_ok=True)
    run([aapt, 'compile', '--dir', ROOT/'app/src/main/res', '-o', out/'resources.zip'])
    run([aapt, 'link', '-o', out/'resources.apk', '-I', android, '--manifest', ROOT/'app/src/main/AndroidManifest.xml',
         '--java', out/'generated', '--min-sdk-version','28','--target-sdk-version','35',
         '--stable-ids',ROOT/'resource-ids.txt','--emit-ids',out/'resource-ids.txt',out/'resources.zip'])
    sources=list((ROOT/'app/src/main/java').rglob('*.java'))+list((out/'generated').rglob('*.java'))
    # javac argument file avoids Windows command length limits and preserves Unicode paths.
    arguments=['-encoding','UTF-8','--release','8','-classpath',str(android),'-d',str(out/'classes')]+[str(p) for p in sources]
    (out/'javac.args').write_text('\n'.join('"'+x.replace(str(ROOT)+os.sep, '').replace('\\','/')+'"' for x in arguments),encoding='utf-8')
    run([java_tool('javac'),'@'+str(out/'javac.args')])
    with zipfile.ZipFile(out/'classes.jar','w',zipfile.ZIP_DEFLATED) as z:
        for p in sorted((out/'classes').rglob('*.class')): z.write(p,p.relative_to(out/'classes').as_posix())
    run([java_tool('java'),'-cp',bt/'lib/d8.jar','com.android.tools.r8.D8','--release','--min-api','28','--lib',android,'--output',out/'dex',out/'classes.jar'])
    shutil.copyfile(out/'resources.apk',out/'unsigned.apk')
    with zipfile.ZipFile(out/'unsigned.apk','a',zipfile.ZIP_DEFLATED) as z:
        for p in sorted((out/'dex').glob('*.dex')):z.write(p,p.name)
    run([align,'-f','-p','4',out/'unsigned.apk',out/'aligned.apk'])
    signing=ROOT/'signing';signing.mkdir(exist_ok=True)
    key=signing/'release.p12';password_file=signing/'password.txt'
    env=os.environ.copy()
    if env.get('SIGNING_KEY_BASE64'):
        import base64
        key.write_bytes(base64.b64decode(env['SIGNING_KEY_BASE64'],validate=True))
        password=env['SIGNING_PASSWORD']
    elif password_file.exists() and key.exists():password=password_file.read_text(encoding='utf-8').strip()
    elif env.get('CI'):raise RuntimeError('CI requires release signing secrets')
    elif key.exists() or password_file.exists():raise RuntimeError('Incomplete signing files; refusing to replace signing identity')
    else:
        password=secrets.token_urlsafe(36);password_file.write_text(password,encoding='utf-8');env['LOCALPREVIEW_SIGNING_PASS']=password
        run([java_tool('keytool'),'-genkeypair','-keystore',key,'-storetype','PKCS12','-alias','release','-keyalg','RSA','-keysize','3072',
             '-validity','10000','-dname','CN=LocalMessagePreview Personal Release','-storepass:env','LOCALPREVIEW_SIGNING_PASS','-keypass:env','LOCALPREVIEW_SIGNING_PASS'],env=env)
    env['LOCALPREVIEW_SIGNING_PASS']=password
    release=ROOT/'release';release.mkdir(exist_ok=True)
    apk=release/f'LocalMessagePreview-{args.version}.apk'
    signer=[java_tool('java'),'-jar',bt/'lib/apksigner.jar']
    run(signer+['sign','--ks',key,'--ks-key-alias','release','--ks-pass','env:LOCALPREVIEW_SIGNING_PASS','--key-pass','env:LOCALPREVIEW_SIGNING_PASS','--out',apk,out/'aligned.apk'],env=env)
    run(signer+['verify','--verbose','--print-certs',apk])
    run([align,'-c','-v','4',apk],stdout=subprocess.DEVNULL)
    sums=hashlib.sha256(apk.read_bytes()).hexdigest()+'  '+apk.name+'\n'
    (release/'SHA256SUMS').write_text(sums,encoding='ascii')
    print(sums.strip())

if __name__=='__main__':build()
