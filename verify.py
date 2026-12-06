"""Inspect the compiled APK, not just source, for the declared security contract."""
from pathlib import Path
import argparse, hashlib, os, re, subprocess, zipfile
import xml.etree.ElementTree as E

root=Path(__file__).resolve().parent
parser=argparse.ArgumentParser();parser.add_argument('--sdk');args=parser.parse_args()
bt=Path(args.sdk)/'build-tools/35.0.0' if args.sdk else root/'tools/build-tools/android-15'
aapt=bt/('aapt2.exe' if os.name=='nt' else 'aapt2')
def call(*cmd):
    return subprocess.check_output([str(x).replace(str(root)+os.sep,'') for x in cmd],cwd=root,text=True,encoding='utf-8',errors='replace')
apk=max((root/'release').glob('*.apk'),key=lambda p:p.stat().st_mtime)
badging=call(aapt,'dump','badging',apk)
permissions=set(re.findall(r"uses-permission: name='([^']+)'",badging))
expected={'android.permission.INTERNET','android.permission.ACCESS_NETWORK_STATE','android.permission.POST_NOTIFICATIONS','android.permission.VIBRATE','android.permission.REQUEST_INSTALL_PACKAGES'}
assert permissions==expected,(permissions,expected)
assert "package: name='tw.localpreview'" in badging
assert "minSdkVersion:'28'" in badging and "targetSdkVersion:'35'" in badging
assert 'application-debuggable' not in badging
assert "launchable-activity: name='tw.localpreview.MainActivity'" in badging and "res/mipmap-anydpi-v33/ic_launcher_q.xml" in badging
tree=call(aapt,'dump','xmltree','--file','AndroidManifest.xml',apk)
for attribute in ('allowBackup','usesCleartextTraffic'):
    assert re.search(r'android:'+attribute+r'[^\n]*=false',tree) or re.search(r'android:'+attribute+r'[^\n]*0x0\b',tree),tree
with zipfile.ZipFile(apk) as z:
    names=z.namelist();assert 'classes.dex' in names
    assert not any(n.endswith(('.p12','.jks','.keystore','.java','.py')) for n in names)
    dex=z.read('classes.dex')
    for forbidden in (b'firebase',b'com/google/android/gms/ads',b'api.line.me',b'buymeacoffee',b'Arvincreator/'):
        assert forbidden not in dex,forbidden
    assert b'https://api.github.com/repos/' in dex and b'kkbox2a/LocalMessagePreview' in dex
    for density in ('mdpi','hdpi','xhdpi','xxhdpi','xxxhdpi'):
        assert any(n.startswith('res/mipmap-'+density) and n.endswith('/ic_app_legacy.png') for n in names),density
    assert 'res/drawable/ic_app.xml' not in names, 'Obsolete icon retained in compiled resources'
resources=call(aapt,'dump','resources',apk)
for line in (root/'resource-ids.txt').read_text().splitlines():
    if not line.strip():continue
    name,value=line.split(' = ')
    assert 'resource '+value+' '+name.split(':',1)[1] in resources,line
digest=hashlib.sha256(apk.read_bytes()).hexdigest()
assert (root/'release/SHA256SUMS').read_text().strip()==digest+'  '+apk.name
print('PASS compiled APK: identity, SDK 28/35, exact permission allowlist, release/non-debuggable, backups disabled, cleartext disabled, no signing material, update repository, SHA-256')
print(tree)
