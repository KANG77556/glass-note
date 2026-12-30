"""Source/manifest isolation checks. Run against a generated trial directory."""
import sys, unittest
from pathlib import Path
import xml.etree.ElementTree as ET
A="{http://schemas.android.com/apk/res/android}"
root=Path(sys.argv.pop(1)) if len(sys.argv)>1 else Path(".")
class Isolation(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.m=ET.parse(root/"AndroidManifest.xml").getroot()
        cls.src="\n".join(p.read_text() for p in (root/"src").rglob("*.java"))
    def test_package_and_provider(self):
        self.assertEqual(self.m.attrib["package"],"kr.glassnote.trial")
        self.assertEqual(self.m.find("application").find("provider").get(A+"authorities"),"kr.glassnote.trial.shot")
        self.assertIn('content://kr.glassnote.trial.shot/shot.jpg',self.src)
        self.assertNotIn("kr.glassnote.app",self.src)
    def test_task_and_shortcut(self):
        for a in self.m.findall("./application/activity"):
            if A+"taskAffinity" in a.attrib:self.assertTrue(a.get(A+"taskAffinity").startswith("kr.glassnote.trial."))
        s=ET.parse(root/"res/xml/shortcuts.xml").find(".//intent")
        self.assertEqual(s.get(A+"targetPackage"),"kr.glassnote.trial")
        self.assertEqual(s.get(A+"targetClass"),"kr.glassnote.trial.SpeakActivity")
    def test_update_isolation(self):
        grants={p.get(A+"name") for p in self.m.findall("uses-permission")}
        self.assertFalse({"android.permission.REQUEST_INSTALL_PACKAGES","android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION"}&grants)
        self.assertNotIn("PackageInstaller",self.src)
        self.assertNotIn("raw.githubusercontent.com/KANG77556/glass-note/main/release",self.src)
        self.assertFalse(any(x.get(A+"name") in (".Updater",".UpdateJob") for x in self.m.findall("./application/*")))
    def test_backup_and_drive_isolation(self):
        self.assertEqual(self.m.find("application").get(A+"allowBackup"),"false")
        self.assertNotIn("takePersistableUriPermission(file",self.src)
        self.assertNotIn('openOutputStream(Uri.parse(to), "wt")',self.src)
        self.assertIn("시험판은 기존 드라이브 파일과 연결하지 않습니다",self.src)
        self.assertIn("static boolean linked(Context c) { return false; }",self.src)
    def test_distinct_name_and_export(self):
        name=ET.parse(root/"res/values/values.xml").find(".//string[@name='app_name']").text
        self.assertEqual(name,"업무 노트 시험판")
        self.assertIn('ui.text("업무 노트 시험판"',self.src)
        self.assertIn('"시험판-" + title + ".hwpx"',self.src)
    def test_ocr_asset_preserved(self):
        for name in ("det.onnx","rec.onnx","layout.js","reader.html"):
            self.assertTrue((root/"assets/ocr"/name).is_file())
if __name__=="__main__":unittest.main()
