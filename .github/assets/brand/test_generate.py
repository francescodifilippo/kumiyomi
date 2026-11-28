import unittest
import xml.etree.ElementTree as ET

import generate

ANDROID = "{http://schemas.android.com/apk/res/android}"


class GenerateTest(unittest.TestCase):

    def test_foreground_fits_the_safe_circle(self):
        self.assertLessEqual(generate.max_radius_dp(), 33.0)

    def test_output_is_deterministic(self):
        self.assertEqual(generate.render("foreground", "vector"), generate.render("foreground", "vector"))

    def test_vector_drawables_are_valid_xml_with_tile_clips(self):
        root = ET.fromstring(generate.render("foreground", "vector"))
        self.assertEqual(root.tag, "vector")
        self.assertEqual(len(root.findall(".//clip-path")), 4)

    def test_monochrome_variants_use_one_colour(self):
        for variant in ["monochrome", "notification"]:
            root = ET.fromstring(generate.render(variant, "vector"))
            colours = {p.get(f"{ANDROID}{a}") for p in root.iter("path") for a in ["fillColor", "strokeColor"]}
            self.assertEqual(colours - {None}, {"#FFFFFFFF"}, variant)

    def test_notification_icon_is_the_kanji_alone_cropped_tight(self):
        root = ET.fromstring(generate.render("notification", "vector"))
        self.assertEqual(root.findall(".//clip-path"), [])
        self.assertLessEqual(float(root.get(f"{ANDROID}viewportWidth")), 200)

    def test_colours_match_the_spec(self):
        svg = generate.render("logo", "svg")
        for colour in ["#3D5A98", "#E9A23B", "#FFFFFF", "#111111"]:
            self.assertIn(colour, svg)


if __name__ == "__main__":
    unittest.main()
