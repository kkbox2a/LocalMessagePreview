import unittest
from pathlib import Path

class ReleaseNotesPolicyTests(unittest.TestCase):
    """The v1.0.5 release shipped a bare compare link because the workflow fell back to
    GitHub auto-notes; keep publishing pinned to the full changelog-derived notes."""
    def test_workflow_uses_changelog_notes_file(self):
        text=(Path(__file__).resolve().parents[1]/'.github/workflows/release.yml').read_text(encoding='utf-8')
        self.assertIn('--notes-file release-notes.md',text)
        self.assertNotIn('--generate-notes',text)
    def test_changelog_section_extractor_finds_latest_version(self):
        import re
        text=(Path(__file__).resolve().parents[1]/'CHANGELOG.md').read_text(encoding='utf-8')
        manifest=(Path(__file__).resolve().parents[1]/'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
        version_match=re.search(r'versionName="([^"]+)"',manifest)
        assert version_match is not None,'AndroidManifest.xml has no versionName'
        version=version_match.group(1)
        match=re.search(r'## '+re.escape(version)+r' [^\n]*\n(.*?)(?=\n## |\Z)',text,re.S)
        self.assertIsNotNone(match,'CHANGELOG.md has no section for '+version)
        assert match is not None
        self.assertTrue(match.group(1).strip(),'CHANGELOG section for '+version+' is empty')

if __name__=='__main__':
    unittest.main()
