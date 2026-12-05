import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch

spec=importlib.util.spec_from_file_location('cleanup',Path(__file__).resolve().parents[1]/'prune-release-apks.py')
cleanup=importlib.util.module_from_spec(spec);spec.loader.exec_module(cleanup)

class ReleaseCleanupTests(unittest.TestCase):
    def setUp(self):
        self.latest={'id':2,'tag_name':'v1.0.2','draft':False,'prerelease':False}
        self.assets=[{'id':21,'name':'LocalMessagePreview-1.0.2.apk','state':'uploaded','size':100},
                     {'id':22,'name':'SHA256SUMS','state':'uploaded','size':100}]
    def fake_api(self,repo,endpoint,**kwargs):
        return {'releases/latest':self.latest,'releases/2/assets?per_page=100':[self.assets],
                'releases?per_page=100':[[self.latest,{'id':1,'tag_name':'v1.0.1'}]],
                'releases/1/assets?per_page=100':[[{'id':11,'name':'old.APK'},{'id':12,'name':'SHA256SUMS'}]],
                'actions/artifacts?per_page=100':[{'artifacts':[{'id':99,'name':'signed-apk'},{'id':100,'name':'test-results'}]}]}[endpoint]
    def test_only_old_apks_and_legacy_binary_artifacts_are_selected(self):
        with patch.object(cleanup,'api',side_effect=self.fake_api):
            keep,remove=cleanup.plan('owner/repo')
        self.assertEqual(keep['id'],2)
        self.assertEqual([x[0] for x in remove],['releases/assets/11','actions/artifacts/99'])
    def test_missing_latest_apk_stops_cleanup(self):
        self.assets.pop(0)
        with patch.object(cleanup,'api',side_effect=self.fake_api),self.assertRaises(RuntimeError):cleanup.plan('owner/repo')
    def test_incomplete_latest_apk_stops_cleanup(self):
        self.assets[0]['state']='new'
        with patch.object(cleanup,'api',side_effect=self.fake_api),self.assertRaises(RuntimeError):cleanup.plan('owner/repo')
    def test_missing_latest_checksum_stops_cleanup(self):
        self.assets.pop()
        with patch.object(cleanup,'api',side_effect=self.fake_api),self.assertRaises(RuntimeError):cleanup.plan('owner/repo')
    def test_dry_run_does_not_delete(self):
        with patch.object(cleanup,'plan',return_value=(self.latest,[('releases/assets/11','old APK')])),patch.object(cleanup,'api') as api,patch('sys.argv',['cleanup']):
            cleanup.main();api.assert_not_called()
    def test_latest_release_change_stops_before_deletion(self):
        with patch.object(cleanup,'plan',return_value=(self.latest,[('releases/assets/11','old APK')])),patch.object(cleanup,'api',return_value={'id':3}) as api,patch('sys.argv',['cleanup','--apply']),self.assertRaises(RuntimeError):cleanup.main()
        self.assertFalse(any(c.kwargs.get('method')=='DELETE' for c in api.call_args_list))

if __name__=='__main__':unittest.main()
