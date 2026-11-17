"""Tests for scrub.py. Run: python3 -m unittest discover -s tools/dumps"""

import os
import tempfile
import unittest

from scrub import scrub_file, scrub_value

SALT = b"s" * 32


class ScrubValueTest(unittest.TestCase):
    def test_same_word_same_result(self):
        self.assertEqual(scrub_value("anna and anna", [], SALT).split()[0], scrub_value("anna", [], SALT))
        self.assertEqual(scrub_value("anna and anna", [], SALT).split()[2], scrub_value("anna", [], SALT))

    def test_case_doesnt_change_the_word(self):
        self.assertEqual(scrub_value("Anna", [], SALT).lower(), scrub_value("anna", [], SALT))

    def test_shape_is_kept(self):
        out = scrub_value("Reel by Some_Name99. Double tap", ["Reel by ", ". Double tap"], SALT)
        self.assertRegex(out, r"^Reel by [A-Z][a-z]{3}_[A-Z][a-z]{3}99\. Double tap$")

    def test_the_word_changes(self):
        self.assertNotEqual(scrub_value("Stella", [], SALT), "Stella")

    def test_kept_phrase_untouched(self):
        self.assertEqual(scrub_value("Reels tab details", ["Reels tab details"], SALT), "Reels tab details")

    def test_kept_phrase_only_at_word_edges(self):
        out = scrub_value("often of", ["of"], SALT)
        self.assertTrue(out.endswith(" of"))
        self.assertFalse(out.startswith("of"))

    def test_entities_digits_emoji_untouched(self):
        value = "View Ann's reels 1.2K &#128079; &quot;x&quot; 🔥"
        out = scrub_value(value, ["View ", "'s reels"], SALT)
        self.assertEqual(len(out), len(value))
        self.assertIn("&#128079;", out)
        self.assertEqual(out.count("&quot;"), 2)
        self.assertTrue(out.endswith(" 🔥"))

    def test_counter_suffix_is_kept(self):
        # Snapchat leaves out strings made only of digits and kKmM.,+ ; a scrambled K would put counters in fingerprints
        self.assertEqual(scrub_value("12.3K", [], SALT), "12.3K")
        self.assertEqual(scrub_value("4u", [], SALT), "4u")

    def test_other_script_becomes_latin_same_length(self):
        # Letters and their combining marks: 6 code points
        self.assertRegex(scrub_value("മലയാളം", [], SALT), r"^[a-z]{6}$")

    def test_different_salt_different_result(self):
        self.assertNotEqual(scrub_value("anna", [], b"a" * 32), scrub_value("anna", [], b"b" * 32))


class ScrubFileTest(unittest.TestCase):
    def test_only_text_and_content_desc_change(self):
        xml = (
            "<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation=\"0\">"
            '<node index="0" text="Stella" resource-id="com.x:id/name" class="android.widget.TextView" '
            'package="com.x" content-desc="Reel by Stella" bounds="[0,0][10,10]" hint="Comment...">'
            '<node index="1" text="" resource-id="" class="Stella" package="com.x" content-desc="" bounds="[1,1][2,2]" />'
            "</node></hierarchy>"
        )
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, "a.xml")
            with open(path, "w", encoding="utf-8") as f:
                f.write(xml)
            scrub_file(path, ["Reel by "], SALT)
            with open(path, encoding="utf-8") as f:
                out = f.read()
        name = scrub_value("Stella", [], SALT)
        expected = xml.replace('text="Stella"', f'text="{name}"').replace('content-desc="Reel by Stella"', f'content-desc="Reel by {name}"')
        self.assertEqual(out, expected)


if __name__ == "__main__":
    unittest.main()
