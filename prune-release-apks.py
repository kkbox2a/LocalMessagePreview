"""Keep only the latest stable Release APK; dry-run unless --apply is supplied.

Run after the new signed APK and SHA256SUMS are successfully published.
Historical releases, tags, checksums and source archives remain available.
Legacy signed-apk Actions artifacts are removed because they duplicate APKs.
"""
import argparse
import json
import re
import subprocess


def api(repo, endpoint, *, method='GET', pages=False):
    command=['gh','api','--method',method,f'repos/{repo}/{endpoint}']
    if pages:command+=['--paginate','--slurp']
    result=subprocess.run(command,check=True,capture_output=True,text=True,encoding='utf-8')
    return json.loads(result.stdout) if result.stdout.strip() else None


def plan(repo):
    latest=api(repo,'releases/latest')
    tag=latest['tag_name']
    if latest['draft'] or latest['prerelease'] or not re.fullmatch(r'v\d+\.\d+\.\d+',tag):
        raise RuntimeError('Latest stable release identity is invalid')
    assets=[a for page in api(repo,f'releases/{latest["id"]}/assets?per_page=100',pages=True) for a in page]
    expected=f'LocalMessagePreview-{tag[1:]}.apk'
    if not any(a['name']==expected and a['state']=='uploaded' and a['size']>0 for a in assets):
        raise RuntimeError('Latest APK is missing or incomplete; no files removed')
    if not any(a['name']=='SHA256SUMS' and a['state']=='uploaded' and a['size']>0 for a in assets):
        raise RuntimeError('Latest checksum is missing; no files removed')
    remove=[]
    releases=[r for page in api(repo,'releases?per_page=100',pages=True) for r in page]
    for release in releases:
        if release['id']==latest['id']:continue
        for page in api(repo,f'releases/{release["id"]}/assets?per_page=100',pages=True):
            for asset in page:
                if asset['name'].lower().endswith('.apk'):
                    remove.append((f'releases/assets/{asset["id"]}',f'{release["tag_name"]}: {asset["name"]}'))
    # Releases are the sole binary distribution channel; do not retain old APK ZIPs in Actions.
    for page in api(repo,'actions/artifacts?per_page=100',pages=True):
        for artifact in page['artifacts']:
            if artifact['name']=='signed-apk':
                remove.append((f'actions/artifacts/{artifact["id"]}',f'legacy Actions APK artifact {artifact["id"]}'))
    return latest,remove


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo',default='kkbox2a/LocalMessagePreview')
    parser.add_argument('--apply',action='store_true')
    args=parser.parse_args()
    if not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+',args.repo):raise ValueError('Invalid repository')
    latest,remove=plan(args.repo)
    print(f'Keep latest APK: {latest["tag_name"]}')
    for endpoint,label in remove:
        print(('Deleting: ' if args.apply else 'Would delete: ')+label,flush=True)
        if args.apply:
            if api(args.repo,'releases/latest')['id']!=latest['id']:
                raise RuntimeError('Latest release changed during cleanup; stopped without further deletion')
            api(args.repo,endpoint,method='DELETE')
    if args.apply:
        _,remaining=plan(args.repo)
        if remaining:raise RuntimeError('Cleanup incomplete; rerun to remove remaining APKs')
    print(f'{"Removed" if args.apply else "Planned"} {len(remove)} old APK assets/artifacts')


if __name__=='__main__':main()
