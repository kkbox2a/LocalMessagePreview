"""Download the two official Windows SDK archives used by build.py, verify, extract.
Linux CI uses the GitHub runner's Android SDK instead. Nothing is installed globally.
"""
from pathlib import Path
import hashlib, urllib.request, zipfile
root=Path(__file__).resolve().parent/'tools'
root.mkdir(exist_ok=True)
for remote,name,digest in [
    ('build-tools_r35_windows.zip','build-tools','af059bb67cf7786f45ee0db85e2d24985df1b4b6'),
    ('platform-35_r02.zip','platform','0bb560a90a7a2cbd0dd8348224d518b638fe7949')]:
    target=root/(name+'.zip')
    if not target.exists():urllib.request.urlretrieve('https://dl.google.com/android/repository/'+remote,target)
    if hashlib.sha1(target.read_bytes()).hexdigest()!=digest:raise RuntimeError('Official repository archive checksum mismatch: '+name)
    with zipfile.ZipFile(target) as z:z.extractall(root/name)
    print('Verified and extracted',name)
