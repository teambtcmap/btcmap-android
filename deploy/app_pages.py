#!/usr/bin/env python3
"""Serves the wasm app's event pages with OpenGraph tags in their HTML.

The app is a client-side program: Caddy serves one static `index.html` for every
path and the browser builds the screen from the URL. Social scrapers do not run
that program, so a shared event link only previews properly when the tags are in
the HTML they fetch. Caddy sends `/events/<id>` (and `/event/<id>`) here,
everything else stays a static file.

The service reads the shell from disk on every request, so replacing it on a
deploy needs no restart. It keeps no state but a short cache of the events it
has fetched, and an unknown or deleted event is answered with the plain shell,
which is the same screen the app shows for that id.
"""

import html
import json
import logging
import os
import re
import threading
import time
import urllib.error
import urllib.request
from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

WEB_ROOT = os.environ.get("BTCMAP_WEB_ROOT", "/srv/http/app.btcmap.org")
SHELL_FILE = "index.html"
API_URL = os.environ.get("BTCMAP_API_URL", "https://api.btcmap.org").rstrip("/")
APP_URL = os.environ.get("BTCMAP_APP_URL", "https://app.btcmap.org").rstrip("/")
PORT = int(os.environ.get("BTCMAP_PAGES_PORT", "8765"))

# How long an event is kept in memory before it is fetched again. The API is
# cheap and cached, but a preview request should not wait on it twice.
EVENT_CACHE_SECONDS = 60
API_TIMEOUT_SECONDS = 3

EVENT_PATH = re.compile(r"^/events?/(\d+)/?$")
SHELL_TITLE = "<title>BTC Map</title>"

# An inline markdown link, as the API's event descriptions carry them. Scrapers
# show the tag's text verbatim, so a preview of `[Taste Bar](https://…)` would
# read as the raw syntax instead of the label.
MARKDOWN_LINK = re.compile(r"\[([^\]]+)\]\(([^)\s]+)\)")

MONTHS = (
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

log = logging.getLogger("btcmap-app-pages")

_events = {}
_events_lock = threading.Lock()


def parse_time(value):
    """The timestamp as a datetime in its own offset, or None."""
    if not value:
        return None
    try:
        return datetime.fromisoformat(value)
    except (TypeError, ValueError):
        return None


def format_day(moment):
    return f"{MONTHS[moment.month - 1]} {moment.day}, {moment.year}"


def format_clock(moment):
    hour = moment.hour % 12 or 12
    meridiem = "AM" if moment.hour < 12 else "PM"
    return f"{hour}:{moment.minute:02d} {meridiem}"


def format_time(value):
    """Formats an ISO timestamp in its own offset, or returns None."""
    moment = parse_time(value)
    if moment is None:
        return None
    return f"{format_day(moment)}, {format_clock(moment)}"


def event_dates(event):
    """The event's local date and time, e.g. 'Jan 16, 2027, 9:00 AM - 6:00 PM'."""
    start = parse_time(event.get("starts_at"))
    end = parse_time(event.get("ends_at"))
    if start is None:
        return format_time(event.get("ends_at"))
    if end is None:
        return f"{format_day(start)}, {format_clock(start)}"
    if start.date() == end.date():
        return f"{format_day(start)}, {format_clock(start)} - {format_clock(end)}"
    return f"{format_day(start)}, {format_clock(start)} - {format_day(end)}, {format_clock(end)}"


def event_title(event):
    name = (event.get("name") or "").strip() or "Bitcoin event"
    return f"{name} - BTC Map"


def plain_description(text):
    """[text] with markdown link syntax reduced to its label."""
    return MARKDOWN_LINK.sub(r"\1", text)


def page_head(event, event_id):
    """The tags that make a shared event link preview, one per line."""
    name = (event.get("name") or "").strip() or "Bitcoin event"
    title = event_title(event)
    dates = event_dates(event)
    # The submitter's own text makes a better preview than the generic tagline;
    # its markdown links are reduced to their labels (scrapers show the tag's
    # text as-is) and its line breaks collapsed, because a meta description is
    # one line.
    description = " ".join(plain_description(event.get("description") or "").split())
    if not description:
        description = "Find places to spend sats wherever you are."
    if dates:
        description = f"{name}, {dates}. {description}"

    url = f"{APP_URL}/events/{event_id}"
    image = f"{API_URL}/v4/events/{event_id}/og"

    def tag(attribute, key, value):
        return f'<meta {attribute}="{key}" content="{html.escape(value, quote=True)}">'

    tags = [
        tag("name", "description", description),
        '<link rel="canonical" href="%s">' % html.escape(url, quote=True),
        tag("property", "og:type", "website"),
        tag("property", "og:site_name", "BTC Map"),
        tag("property", "og:title", title),
        tag("property", "og:description", description),
        tag("property", "og:url", url),
        tag("property", "og:image", image),
        tag("property", "og:image:width", "600"),
        tag("property", "og:image:height", "315"),
        tag("name", "twitter:card", "summary_large_image"),
        tag("name", "twitter:site", "@btcmap"),
        tag("name", "twitter:title", title),
        tag("name", "twitter:description", description),
        tag("name", "twitter:image", image),
    ]
    return "\n".join(tags)


def render(shell, head, title):
    """Returns [shell] with the title and tags filled in."""
    title_tag = f"<title>{html.escape(title, quote=False)}</title>"
    if SHELL_TITLE in shell:
        shell = shell.replace(SHELL_TITLE, title_tag, 1)
    if "</head>" in shell:
        shell = shell.replace("</head>", head + "\n</head>", 1)
    return shell


def fetch_event(event_id):
    """The event's JSON, or None when the API has no live record for [event_id]."""
    now = time.monotonic()
    with _events_lock:
        cached = _events.get(event_id)
        if cached and cached[0] > now:
            return cached[1]

    event = None
    request = urllib.request.Request(
        f"{API_URL}/v4/events/{event_id}",
        headers={"Accept": "application/json", "User-Agent": "btcmap-app-pages"},
    )
    try:
        with urllib.request.urlopen(request, timeout=API_TIMEOUT_SECONDS) as response:
            event = json.load(response)
    except (urllib.error.URLError, OSError, ValueError) as error:
        # A deleted event, or the API being unreachable, is not an error for the
        # page: it falls back to the plain shell, exactly like the app would.
        log.info("event %s: %s", event_id, error)

    with _events_lock:
        _events[event_id] = (now + EVENT_CACHE_SECONDS, event)
    return event


def event_page(event_id):
    with open(os.path.join(WEB_ROOT, SHELL_FILE), encoding="utf-8") as file:
        shell = file.read()

    event = fetch_event(event_id)
    if not event:
        return shell
    return render(shell, page_head(event, event_id), event_title(event))


class Handler(BaseHTTPRequestHandler):
    server_version = "btcmap-app-pages"
    protocol_version = "HTTP/1.1"

    def do_GET(self):
        self.respond(head=False)

    def do_HEAD(self):
        self.respond(head=True)

    def respond(self, head):
        path = self.path.split("?", 1)[0]

        if path == "/healthz":
            self.send_body(200, "ok\n", "text/plain; charset=utf-8", head)
            return

        match = EVENT_PATH.match(path)
        if not match:
            self.send_body(404, "Not found\n", "text/plain; charset=utf-8", head)
            return

        event_id = int(match.group(1))
        try:
            body = event_page(event_id)
        except OSError as error:
            log.error("could not read the shell: %s", error)
            self.send_body(500, "Internal error\n", "text/plain; charset=utf-8", head)
            return

        log.info("event %s", event_id)
        self.send_body(200, body, "text/html; charset=utf-8", head)

    def send_body(self, status, body, content_type, head):
        payload = body.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        if not head:
            self.wfile.write(payload)

    def log_message(self, fmt, *args):
        log.info("%s %s", self.address_string(), fmt % args)


def main():
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    server.daemon_threads = True
    log.info("serving %s on 127.0.0.1:%s", WEB_ROOT, PORT)
    server.serve_forever()


if __name__ == "__main__":
    main()
