"""Download and verify official Windows/Linux SDK archives. No global installation."""
from pathlib import Path
import hashlib, urllib.request, zipfile, os, stat
root=Path(__file__).resolve().parent/'tools'
root.mkdir(exist_ok=True)
build_tools=('build-tools_r35_windows.zip','build-tools','af059bb67cf7786f45ee0db85e2d24985df1b4b6') if os.name=='nt' else ('build-tools_r35_linux.zip','build-tools','2cfaa0bbb2336e9ec18ed3ecea84fa2e2af607bc')
for remote,name,digest in [
    build_tools,
    ('platform-35_r02.zip','platform','0bb560a90a7a2cbd0dd8348224d518b638fe7949')]:
    target=root/(name+'.zip')
    if not target.exists():urllib.request.urlretrieve('https://dl.google.com/android/repository/'+remote,target)
    if hashlib.sha1(target.read_bytes()).hexdigest()!=digest:raise RuntimeError('Official repository archive checksum mismatch: '+name)
    destination=(root/name).resolve()
    with zipfile.ZipFile(target) as z:
        for entry in z.infolist():
            path=(destination/entry.filename).resolve()
            if not path.is_relative_to(destination):raise RuntimeError('Unsafe archive path')
            mode=entry.external_attr>>16
            if os.name!='nt' and stat.S_ISLNK(mode):
                link=z.read(entry).decode();path.parent.mkdir(parents=True,exist_ok=True)
                if not (path.parent/link).resolve().is_relative_to(destination):raise RuntimeError('Unsafe archive link')
                if not path.exists():path.symlink_to(link)
            else:
                z.extract(entry,destination)
                if os.name!='nt' and mode & 0o777:path.chmod(mode & 0o777)
    print('Verified and extracted',name)
