import unittest

import app_pages

EVENT = {
    "id": 154,
    "name": "Bitcoin Day Naples",
    "starts_at": "2027-01-16T09:00:00-05:00",
    "ends_at": "2027-01-17T06:00:00-05:00",
}

SHELL = """<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <title>BTC Map</title>
</head>
<body></body>
</html>
"""


class FormatTimeTest(unittest.TestCase):
    def test_formats_the_events_own_wall_clock_time(self):
        self.assertEqual(
            "Jan 16, 2027, 9:00 PM",
            app_pages.format_time("2027-01-16T21:00:00-05:00"),
        )

    def test_midnight_is_twelve_am(self):
        self.assertEqual(
            "Jan 17, 2027, 12:05 AM",
            app_pages.format_time("2027-01-17T00:05:00+02:00"),
        )

    def test_missing_or_invalid_timestamp_is_none(self):
        self.assertIsNone(app_pages.format_time(None))
        self.assertIsNone(app_pages.format_time(""))
        self.assertIsNone(app_pages.format_time("not a date"))


class EventDatesTest(unittest.TestCase):
    def test_range(self):
        self.assertEqual(
            "Jan 16, 2027, 9:00 AM - Jan 17, 2027, 6:00 AM",
            app_pages.event_dates(EVENT),
        )

    def test_same_day_range_names_the_day_once(self):
        self.assertEqual(
            "Jan 16, 2027, 9:00 AM - 6:00 PM",
            app_pages.event_dates({
                "starts_at": "2027-01-16T09:00:00-05:00",
                "ends_at": "2027-01-16T18:00:00-05:00",
            }),
        )

    def test_start_only(self):
        self.assertEqual(
            "Jan 16, 2027, 9:00 PM",
            app_pages.event_dates({"starts_at": "2027-01-16T21:00:00-05:00"}),
        )

    def test_missing(self):
        self.assertIsNone(app_pages.event_dates({}))


class EventTitleTest(unittest.TestCase):
    def test_names_the_event_and_the_app(self):
        self.assertEqual(
            "Bitcoin Day Naples - BTC Map",
            app_pages.event_title(EVENT),
        )

    def test_falls_back_when_the_name_is_blank(self):
        self.assertEqual("Bitcoin event - BTC Map", app_pages.event_title({"name": "  "}))


class PageHeadTest(unittest.TestCase):
    def test_describes_the_event_and_points_at_its_image(self):
        head = app_pages.page_head(EVENT, 154)

        self.assertIn('<meta property="og:title" content="Bitcoin Day Naples - BTC Map">', head)
        self.assertIn(
            "Bitcoin Day Naples, Jan 16, 2027, 9:00 AM - Jan 17, 2027, 6:00 AM.",
            head,
        )
        self.assertIn(
            '<meta property="og:image" content="https://api.btcmap.org/v4/events/154/og">',
            head,
        )
        self.assertIn(
            '<link rel="canonical" href="https://app.btcmap.org/events/154">',
            head,
        )
        self.assertIn('<meta name="twitter:card" content="summary_large_image">', head)
        self.assertIn('<meta property="og:site_name" content="BTC Map">', head)

    def test_escapes_the_name(self):
        head = app_pages.page_head({"name": 'Kiosk "87" <Berlin>'}, 7)

        self.assertIn(
            '<meta property="og:title" content="Kiosk &quot;87&quot; &lt;Berlin&gt; - BTC Map">',
            head,
        )

    def test_omits_the_dates_when_the_api_has_none(self):
        head = app_pages.page_head({"name": "Meetup"}, 8)

        self.assertIn(
            '<meta name="description" content="Find places to spend sats wherever you are.">',
            head,
        )

    def test_uses_the_event_description_on_one_line(self):
        head = app_pages.page_head(
            {**EVENT, "description": "Talks and\nworkshops, all welcome."},
            154,
        )

        self.assertIn(
            '<meta name="description" content="Bitcoin Day Naples, '
            "Jan 16, 2027, 9:00 AM - Jan 17, 2027, 6:00 AM. "
            'Talks and workshops, all welcome.">',
            head,
        )

    def test_reduces_markdown_links_to_their_labels(self):
        self.assertEqual(
            "Meet at Taste Bar & Restaurant in Bangtao",
            app_pages.plain_description(
                "Meet at [Taste Bar & Restaurant](https://example.com/taste) in Bangtao"
            ),
        )

    def test_reduces_markdown_links_in_the_head(self):
        head = app_pages.page_head(
            {**EVENT, "description": "Meet at [Taste Bar](https://example.com/t) tonight"},
            154,
        )

        self.assertIn("Meet at Taste Bar tonight", head)
        self.assertNotIn("](https://example.com/t)", head)


class RenderTest(unittest.TestCase):
    def test_replaces_the_title_and_inserts_the_tags(self):
        page = app_pages.render(
            SHELL,
            '<meta property="og:title" content="Bitcoin Day Naples - BTC Map">',
            "Bitcoin Day Naples - BTC Map",
        )

        self.assertIn("<title>Bitcoin Day Naples - BTC Map</title>", page)
        self.assertNotIn("<title>BTC Map</title>", page)
        self.assertEqual(1, page.count("og:title"))
        self.assertLess(page.index("og:title"), page.index("</head>"))

    def test_inserts_the_tags_when_the_shell_has_no_title(self):
        page = app_pages.render("<html><head></head></html>", "<meta name=description>", "X")

        self.assertIn("<head><meta name=description>\n</head>", page)


class EventPathTest(unittest.TestCase):
    def test_matches_both_spellings_and_a_trailing_slash(self):
        self.assertEqual("154", app_pages.EVENT_PATH.match("/events/154").group(1))
        self.assertEqual("154", app_pages.EVENT_PATH.match("/events/154/").group(1))
        self.assertEqual("154", app_pages.EVENT_PATH.match("/event/154").group(1))

    def test_does_not_match_other_paths(self):
        for path in ("/", "/events", "/events/abc", "/events/1/extra", "/merchant/1"):
            self.assertIsNone(app_pages.EVENT_PATH.match(path), path)


if __name__ == "__main__":
    unittest.main()
