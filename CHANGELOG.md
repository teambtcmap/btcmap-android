# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

- Carry the place field into a duplicated event: duplicating a meetup from My events seeded the name, website, dates and description but dropped the event's OpenStreetMap place link, so the copy lost its venue and asked the user to search for it again; the add-event form now opens with the link filled in on both the shared root and the desktop host, including when Android restores the route

- Translate the my-events "Upcoming" and "Past" section headings into every app language: both were English-only, so a translated screen still split into English sections; the catalog now carries `my_events_upcoming` and `my_events_past` for all 35 translations, keeping each language's word for events (Предстоящие/Прошедшие, Kommende/Vergangene, Yaklaşan/Geçmiş and so on)

- Focus the my-events map pane on the chosen event, and let a click on the map clear it: picking a card or a pin now leaves only that event's pin on the pane — including a past event's, whose pin the default view hides — and flies to it, so the other events no longer clutter the view; clicking anywhere on the map drops the selection, brings the default pins back and returns the camera to the opening fit, as if the screen had just been opened

- Lay a my-events card out as one list-item row instead of a title block above a footer: the name and date now share the row with the review badge and the action overflow, all vertically centred, so the menu button's 48 dp height no longer left an almost empty footer under a short date and the card is about a third shorter; a phone card keeps its map banner above the row

- Translate the my-events Duplicate and Edit event actions into every app language: both strings only ever had English text, so the overflow menu showed them in English under any other language, and the edit form's own title was English too; the catalog now carries `event_duplicate` and `edit_event` for all 35 translations, each following the language's existing word for events (Veranstaltung, begivenhed, arrangement, evenemang and so on) instead of assuming the English "event"

- Plot only upcoming events on the my-events map pane, and fit its opening camera to them: once past events had pins too, the pane opened zoomed out over meetups that had already happened, making the ones still ahead small and off-centre; with nothing upcoming the pane still frames the past events' part of the world but draws no pins for them, and with no events at all it opens where the main map was last left instead of at a made-up point — the rail's empty message now sits beside that map on a wide window rather than replacing the whole screen

- Move a my-events card's actions into an overflow menu and add edit and delete: duplicate was a text button and delete was a "Revoke" button shown only to pending submissions, so the row is now a status plus one menu holding Duplicate, Edit and Delete, where edit and the delete of a live or rejected event are offered only to a user who may manage events (the API refuses everyone else), and a pending submission can always be deleted by its submitter through the revoke path; deleting asks for confirmation first, in the same dialog the event screen uses, and a failure keeps the dialog open with the error — the edit action reaches the form through the shared root and the desktop host alike, which had its own copy of the profile screen and needed the same wiring

- Drop the "Live" chip from a past event on the my-events screen: the section heading already says the event is over, so the pill read as though it were still running; a past card now leaves the status slot empty and keeps its actions on the trailing edge, while "Pending review" and "Rejected" still show for past events because they still need the user's attention, and an upcoming live event keeps its chip

- Split the my-events list into an upcoming and a past section: the cards used to run together in one column, so the events still to happen and the ones already over were told apart only by reading each date, and now a heading separates the two in both the single-column list and the desktop/tablet rail; the upcoming cards keep their soonest-first order, the past ones their most-recent-first order, an event stays upcoming until it ends — so an ongoing multi-day meetup is not filed away after its first day — and a heading disappears when its section has no cards, including after a revoke empties it, while the map pane still plots every card

- Keep the event screen in step with the cache: a deep link opened right after an update resolved the event from the migrated cache before the re-download that fills the new description column had run, and the screen kept that copy, so the description looked missing until the link was opened again; the details screen now follows the sync's `EventsChanged` and re-reads its row, on both the shared route and the desktop

- Offer edit on the full-screen event screen, and let its actions collapse into an overflow menu: the pencil is drawn for an event manager, admin or root — the privileged role the API's `PATCH` requires — beside delete, which keeps its submitter-revoke rule; `ScreenPage` watches the title's own layout and replaces the actions with a single overflow button when the text had to be ellipsized, so a long event name is not squeezed by two icons on a phone; the delete confirmation was split from its trigger so the bar icon and the menu item share one dialog, and `EditEvent` remembers whether it was opened from the event screen, whose "back to the map" then drops the now-stale screen underneath rather than showing the pre-edit copy

- Hide the website row for an event whose site is the submission placeholder: the add-event form sends `https://btcmap.org` because the endpoint requires the field, so an event without a real page showed a link to BTC Map itself on its screen, in the moderator queue, and in the calendar hand-off (the `.ics` `URL` and the Android insert intent's description); `Event.displayWebsite` treats the bare site — with an optional trailing slash or casing — as absent, while deeper `btcmap.org` links are left alone

- Add an event to the user's calendar from its screen: a labelled action next to Directions hands the event over — Android opens the calendar app's new-event editor pre-filled (a permission-free insert intent), the desktop writes an `.ics` and opens it with the handler registered for `text/calendar`, and the browser downloads the `.ics` — with a stable per-event UID so importing it twice updates one entry, UTC times, no end time invented for an event the API leaves open, the description's markdown links reduced to their labels, and long lines folded at RFC 5545's 75 octets; the markdown parser moved to the shared module so the screen and the calendar hand-off read a description the same way

- Lay the event screen out for large windows: below 600 dp it keeps the phone layout, from there the single column's map takes half the column's width instead of a fixed 240 dp strip, and from 1024 dp the screen splits into a full-height map pane beside a capped, scrolling details pane with its own headline, dates, a labelled directions action, the website and a selectable description — the map flush with the top bar and the window's left edge, so no dead band sits above it, and the text starting just under the bar where the phone body starts it, with the text pane's own 32 dp padding as the only gutter, so the text sits as far from the map as from the window's right edge — and the single-column body's map is now full-bleed under the bar as well, 240 dp on a phone and up to 360 dp on a wider window, instead of a rounded card with a 16 dp gap above it — so the map stops scrolling away and the text keeps a readable measure; the map's event sheet now caps and centres its header and body at the 600 dp body width instead of running edge to edge on a desktop window, and the standalone screen's directions action moved from the top bar to the labelled button in the body, which is the roomier place for a screen's primary action

- Open an event full screen from the map's event sheet: its header now carries an expand action that pushes the standalone event screen a `/events/<id>` deep link opens, so the half-height sheet is one tap away from the full view; like directions and edit the action is host-driven and drawn only when the host offers it

- Bring the browser to the front when a desktop link opens: under Wayland the focus follows the launcher rather than the browser (neither Compose, which draws through XWayland, nor the `Desktop.browse` launcher owns a surface to mint an xdg-activation token), so the new tab appeared behind the app and the click looked dead; after handing an `http(s)` URL over, the desktop app now loads a small KWin script over D-Bus that raises the default browser's window (or waits for it when the browser was not running) and unloads it ten seconds later — KDE-only and best effort, so other desktops and sessions without `gdbus`/`qdbus` keep the old behaviour, and `mailto:`/`lightning:` URIs are still left to their own handler

- Render markdown links in an event's description instead of showing their source: the API's free-form descriptions carry inline links such as `[Taste Bar & Restaurant](https://www.google.com/maps/…)` (the cached Bangtao meetup of Dec 14, 2026 is one), and the event screen and review queue drew that syntax literally, so a link is now shown as its underlined label and opens through the host's URL handler — the website row and the description share one `onOpenUrl` callback, targets that are not `http(s)`/`mailto` (or are malformed, or are image syntax) stay visible as text rather than becoming tappable, and the web share preview strips the link syntax from its meta description

- Cache, show and edit an event's description: API v4 returns a free-form `description` (omitted when empty) that the app dropped on the floor, so events now store it (`event.description`, schema version 113) and the event screen renders it below the website link, the add and edit forms have a description field whose blank value clears it, duplicating an event carries it over, and the moderator queue shows it before the reviewer approves; the migration also rewinds the event sync cursor so cached events get their descriptions backfilled, because the edit form submits an explicit null for a description it never read and would otherwise erase it on the server

- Fix the web app's white page on iOS 27 and Safari 27.2: WebKit corrupts float arguments on JavaScript tail calls into WebAssembly (WebKit bug 329421), and every `skiko.mjs` export wrapper is such a call, so Skia received NaN coordinates and painted nothing without an error (Compose issue CMP-10986); a webpack loader now rewrites each wrapper so its call is not in tail position, and a build check fails if any tail-call wrapper still reaches the bundle, so a Skiko or minifier change cannot silently bring the white page back
- Explain a web app that cannot start instead of showing a blank page: the shell now draws a plain-HTML loading spinner (ComposeViewport empties its container, so the app mounts in `#app` beside it and removes the spinner after its first frame), validates that the browser supports the Wasm GC and exception-handling proposals the app is built on so an iPhone that needs iOS 18.2 or has Lockdown Mode on gets that message rather than white, and replaces the spinner with the error and a Reload button when the script fails, throws, or has not started after two minutes
- Drop a deleted event's pin straight away: deleting from the map's event sheet now starts a sync, because the pins are drawn from the local cache and the sheet leaves the route on the map, so nothing fetched the tombstone until the next entry to the map; the same request now also refreshes the mobile and web sheets, which had the same gap
- Queue a sync requested while one is running instead of ignoring it: a delete (or any other change) made during the initial sync used to wait for the next run, and now runs once more right after the one in progress
- Send the picked place link when the desktop app creates an event: the add-event form's place field was dropped before the request, so a new event reached the API without its `place_osm_id` and its edit form opened with the field empty, while the Android and web hosts already carried it
- Make the add-event form's website optional: the field no longer shows a required error or blocks a submission, and an empty one is sent as `https://btcmap.org` because the endpoint requires a value, so the label reads "Website (optional)" and the edit form that shares it sends the same fallback when an event's site is cleared
- Label the add-event form's fields after what they hold: the name field reads "Event name" instead of a bare "Name", and the OpenStreetMap ID field reads "Place Name", matching the search it offers, in both the add and the edit form that share it
- Open the phone's own maps app from the web app's directions buttons: on Android the coordinates go out as a `geo:` URI, so the tap opens the installed navigation app or the system's app chooser, and on iOS it opens Apple Maps, instead of loading the OpenStreetMap directions page in a new tab; a desktop browser has no handler for either and keeps the OpenStreetMap page, and the Android app's own directions action is unchanged
- Give the web app's event links a real preview: Caddy proxies `/events/<id>` (and `/event/<id>`) to a small origin renderer that serves the same app shell with the event's OpenGraph tags filled in from `GET /v4/events/{id}`, using `/v4/events/{id}/og` as the image and a canonical URL, so scrapers that do not run the wasm app see the event's name, local dates and map; unknown or deleted ids still get the plain shell, the pages are held at the edge for five minutes so an edited event refreshes, and `devtools app deploy-web` now installs the renderer, its systemd unit and the Caddy site config (validated before the reload, with the previous copy restored when Caddy rejects it)
- Title the web app's browser tab after the screen on top, so a link opened in a private tab or a second app tab is recognisable: an event's screen sets the title to its name and the app's name (for example "Bitcoin Day Naples - BTC Map"), and the map and the other screens keep "BTC Map"
- Run the web app from an in-memory database in private windows instead of refusing to start: a Firefox private window rejects `navigator.storage.getDirectory()`, and the worker reported that as "BTC Map is probably already open in another tab" because it treated every failure to install the OPFS pool as the single-tab lock; the worker now checks for OPFS first, falls back to a per-tab in-memory database when there is none (re-seeding from the CDN on the next start, and telling the console why), and keeps the shared pool and its single-tab lock wherever OPFS is available
- Resolve deep links in the web app: `https://app.btcmap.org/events/<id>` now opens that event and `https://app.btcmap.org/merchant/<id>` selects the place on the map, preferring the local database and falling back to the API for an event it has not synced yet (an unknown or deleted id leaves the app on the map); the page is rooted at `/` so a nested path still loads the script, the SQLite worker, the typeface and the CDN snapshots, the Caddy config serves the app shell under `/events/`, `/event/` and `/merchant/` instead of a 404 the pull zone would cache, and the shared parser accepts both `event/<id>` and `events/<id>` on `btcmap.org` and `app.btcmap.org`

- Open the my-events map pane already fitted to the events, and drop MapLibre's logo and the expanding attribution pill from it: the pane used to open at a world view and animate to the events, so it first had to load the planet's raster and vector tiles — including the CJK glyph ranges the app deliberately does not bundle, which are fetched over HTTP with a ten-second timeout and make MapLibre drop whole tiles while they are missing — and showed a bare basemap with half-loaded tiles for seconds before settling; the initial camera is now computed from the pane's size before the map is created, and a resize refits without animating through every intermediate zoom, and the fit frames the pins instead of their coordinates by growing the bounds by a pin's size and centring on those, so the top and bottom margins are even instead of the topmost pin's body sitting against the pane's top edge with a pin height of empty space below the bottommost one

- Lay the my-events screen out as a card rail beside one overview map on windows and tablets at least 840 dp wide, instead of a single column of full-width cards: the pane plots every submitted event with the app's own pin, flies to the event of the card the user selects, and selects the card whose pin was tapped, so the list and the map stay on the same event, while the rail drops the per-card map banners so the screen runs one map runtime instead of one per visible card; a card is now a click target, tinted on hover with the mouse and outlined in the primary colour while selected, and below the breakpoint the list is capped at the shared 600 dp content width and the banner follows a 2.5:1 ratio instead of a fixed 140 dp height, so a tablet-sized window no longer stretches the rows edge to edge

- Quit by halting the JVM instead of letting the window close through AWT's shutdown hook: the teardown un-maximized the window for a frame (the resize flash on close) and then segfaulted drawing the map, which locks Skiko's drawing surface after its X visual is already gone (`XVisualIDFromVisual`); closing is now immediate, with no resize flash and no crash
- Open the desktop window with the logo on a theme-coloured splash while the database, the settings, the API client and the UI are still loading, start that load on a background thread from `main` so it overlaps with the JVM and Compose start-up, wait for the window manager to report the window maximized before drawing anything, and paint the window's AWT background in the app colour from the start: Compose composes its first frame at the window's initial size, so a plain maximized window drew the splash in an 800x600 rectangle in the corner, while sizing the window explicitly needed the AWT UI scale and got it wrong when the app was started from the file manager rather than a shell (a strip of the desktop down each side, or half the screen height); the window is now maximized by the window manager at any scale, and the dark splash with the logo fills it from 0.7 s, with the map at 1.6 s
- Ship the 0.8 MB subset of the Material Symbols font the web build already carries instead of the 11 MB variable font: the desktop only draws ligatures at the default axes, so the subset keeps every name it can render, parsing it costs 34 ms instead of 142 ms, and the AppImage is 4 MB smaller
- Record a class-data-sharing archive while the AppImage is built: the jlink runtime ships none, so every launch re-read and verified the same classes from a hundred jars; with the archive the window appears at 0.4 s instead of 0.75 s and the first map frame at 1.6 s instead of 2.0 s, for about 9 MB more in the image
- Fix the desktop AppImage never opening from a task bar pin: the window was matched to the `.desktop` file inside the AppImage's squashfs mount, so the pinned launcher pointed at a `/tmp/.mount_*` path that is deleted when the app quits (and whose suffix changes on every start); the AppImage now installs its own entry and icon under `$XDG_DATA_HOME` and refreshes them when the file moves, so the shell resolves the window through a stable entry and the pin keeps working across restarts (opt out with `BTCMAP_NO_DESKTOP_INTEGRATION=1`)
- Stop `./devtools run` from writing a hidden `btcmap-desktop-dev.desktop` into the user's application directory: its `StartupWMClass` also matched the AppImage's window and took over the task bar pin, and its `Exec` ran `./gradlew` from whatever directory the launcher started in — `$HOME` when clicked, where it failed instantly with no terminal to show the error
- Save the map camera once the camera settles instead of on every move end, and store its five settings in one transaction: the browser emits a move end per frame while panning, and every one used to write five separate rows to the local database, each a file-system commit that queued ahead of the map's own queries
- Write places to the database several rows per statement instead of one per row: each row was a separate message to the browser's SQLite worker, so a sync chunk of 500 rows queued in front of every map query and held the pins back for tens of seconds
- Stop the map's viewport refresh from queueing behind itself in the browser: a stale result no longer re-requests immediately (each completion used to spawn the next query while the camera was moving, and the worker's queue grew to minutes), and a hidden marker kind is no longer queried at all
- Keep map pins following a drag in the browser at a pace the one shared thread can afford: the viewport is refreshed every 400 ms while the camera moves (120 ms on Android and the desktop), instead of piling up publishes the browser then has to draw after the fling ends
- Read the viewport's features inside effects rather than in the map screen's composition, so a viewport update no longer recomposes the whole screen — on the browser that recomposition was most of a frame
- Paint event pins in the boosted marker colours, so an event stands out from places and exchanges the way a boosted place does
- Draw the cluster bubble as an antialiased bitmap instead of a circle layer, whose edge this renderer draws without antialiasing and so showed a stair-stepped border
- Let the style ask for marker images as it needs them (its missing-image resolver) instead of pre-registering every variant and dropping/re-declaring all marker layers whenever a new icon or badge appeared; a theme or scale change now repaints them by re-resolving
- Group every map object kind into one shared grid: a merchant, an event, an exchange and a note in the same square now become a single cluster carrying the total count, instead of each kind drawing its own bubble on the same spot or a single pin blending into another kind's cluster
- Draw map pins while a pan is in progress instead of only after it stops: the viewport is refreshed every 120 ms while the camera moves, so a drag no longer shows a bare map that fills in after release, and the settle wait after the camera stops is down to 50 ms
- Make map pins appear as soon as a scroll stops: a wheel zoom reports its move end while the camera is still easing, so the map now waits for the camera to actually stop before querying instead of fetching, publishing and discarding a viewport it has already left
- Group map markers into zoom-sized grid cells in the database query: a world view now sends a few hundred clusters instead of every place on the planet, cutting the GeoJSON from megabytes to kilobytes so the map no longer spends a second or more parsing, tiling and clustering pins that render as a handful of bubbles; the counts stay exact because the cells carry the real number of places
- Cut the time it takes for map pins to appear after a pan or zoom: query the visible viewport as soon as the camera settles (80 ms instead of 200 ms) instead of an expanded box several times its size, build the marker bitmaps off the UI thread so a new area no longer stalls the frame while hundreds of pins are drawn, and parse the pin outline once per marker size instead of once per bitmap
- Stop re-querying the viewport on every camera move in the web app: coalesce moves so one query runs at a time (the SQLite worker cannot cancel a running query), and re-query straight away when a result arrives for a viewport the camera has already left instead of leaving the map empty until the next move
- Follow the system light/dark theme on the web startup screen and match the page background to it, so a dark-mode user no longer gets a white splash before the app loads
- Serve a subset Material Symbols font to the web app: the full variable typeface is instanced at the default axes and subset to the icon ligature set, dropping it from 11 MB to 0.8 MB and cutting the main-thread typeface parse that stalled the first frame; rebuild it with `./devtools app bundle-web-font`
- Seed the web app's database in much smaller batches (500 places, 25 areas, 200 comments and events), so importing the bundled snapshots no longer blocks the main thread for up to a second at a time
- Stop mobile browsers from pinch-zooming the page in the web build: lock the viewport scale, disable touch actions on the page and canvas, and suppress Safari's gesture events, so pinch and pan go to the map
- Fix the web build not rendering SVG community icons: register Coil's SVG decoder and make the app's image loader Coil's singleton, so both the direct community icon URLs and the area image endpoint's SVG responses decode
- Add a browser build: a `:webApp` host renders the shared Compose UI in Chrome/Firefox through a wasmJs executable, with the map, markers, search, settings and the rest of the shared screens, a persisted SQLite database in the browser's Origin Private File System (a second tab, which cannot share the single-tab pool, is refused with a clear error instead of silently using a throwaway in-memory database), fresh installs seeded from the same place, area, comment and event snapshots Android bundles and served from the CDN origin (so only the first sync fetches the delta from the API), and the Material Symbols typeface loaded from the same asset the Android app uses; build it with `./gradlew :webApp:wasmJsBrowserDistribution`, or deploy with `./devtools app deploy-web`, which builds, rsyncs to `app.btcmap.org` and purges its Bunny pull zone
- Add a WebAssembly (wasmJs) target to the shared Compose UI now that Compose Multiplatform 1.13.0 and MapLibre Compose 0.21.0 publish wasmJs artifacts: move the event wall-clock times from `java.time` onto kotlinx-datetime, localize dates through `Intl.DateTimeFormat` on the browser, drop the `runBlocking` database bridge by making the search and the database stats page suspending, keep the MapLibre offline packs on Android/desktop behind a common interface, and leave QR encoding and pinyin as JVM-only for now

- Upgrade to Compose Multiplatform 1.13.0 and MapLibre Compose 0.21.0: map gestures glide with the native engine (pans, momentum and pinch zoom, with rotation haptics), snapping covers zoom and pitch as well as rotation, the map keeps its loaded tiles and render session while the app is backgrounded, and the text and accessibility fixes from both releases land on every platform
- Publish the Windows beta under `/builds` beside the APKs and the AppImage, as `btcmap-beta.msix` and `btcmap-beta.exe`, instead of the versioned `btc-map-*` files under `/desktop/beta`; the portable `.zip`, Conveyor's generated download page, its redundant `updatecheck.exe` site copy and the PowerShell install script are no longer published (the MSIX keeps its own helper)
- Publish the macOS beta archive under `/builds` as `btcmap-beta-mac.zip` beside the other betas, instead of the versioned `btc-map-*-mac-aarch64.zip` under `/desktop/beta`; the Sparkle appcast stays on the desktop site, because installed copies have that feed URL baked in
- Cluster every visible map object kind together: merchants, events, exchanges and notes now share one clustered source, so a cluster can mix kinds instead of only counting objects of one kind
- Keep the map's markers after switching the map style in Settings: a style reload now re-registers the marker bitmaps instead of leaving only the basemap visible
- Turn the map's marker filter into independent toggles: merchants, events, exchanges and notes each have a button of their own, with exchanges (ATMs) starting hidden to keep the map readable and the other three starting visible; each button shows or hides only its own kind so users can mix and match them, the mix is persisted across restarts, a visible kind gains a border in the same colour as its icon and a hidden one fades to 60% opacity without a border instead of the old orange accent
- Fix event and note pins landing too high above their sheets on a tall window: Material only offers the half-expanded bottom-sheet anchor when the content is at least half the screen tall, so a short sheet rested lower than the camera padding expected; both sheets now fill at least half the window
- Give the desktop map's search bar a 24dp edge margin, matching the side controls and Material 3's unfocused search-bar margin instead of the 16dp Android uses above the status-bar inset
- Edit an event straight from the map's event sheet: an event manager, admin or root gets a pencil that opens the add-event form pre-filled with the event's name, website, position and times, and saving it patches the event instead of submitting a new one; the screen caps and centres its map and fields on wide windows like the other add screens
- Fix saving a place or area crashing the app when the save fails — a failed request, or an expired session whose user is no longer cached — by reporting the error instead of letting it escape the screen's coroutine
- Fix a crash when the app exits after logging out: the exit no longer calls `requireActivity()` on a fragment that has already detached

- Update the beta in place: the map's update button now downloads the new APK with a progress bar and hands it to the Android package installer instead of opening it in a browser, the beta manifest carries a build time so a rebuild at the same version code is still offered, and the beta's settings gain an About section with the running version and a manual update check
- Move the Android beta APKs to `cdn.static.btcmap.org/builds/btcmap-beta.apk` and `-universal.apk` and publish an `android-beta` entry in the shared `metadata.json`; the old flat beta manifest stays updated and points at the new APK, so installed beta builds migrate on their next update, and the Android updater now reads the metadata entry and falls back from the CDN to the origin URL
- Update the Linux beta AppImage in place: it checks the manifest its deploy publishes, offers the new build from the map and the settings' About section, downloads it with progress, verifies the manifest's SHA-256, replaces the running file atomically and restarts the app; a failed download or checksum leaves the installed build untouched
- Give the desktop window the BTC Map icon in its title bar instead of the default Java mascot, using the same icon the AppImage's desktop entry already carries
- Move the map's compass from under the search bar to the top of the right-hand button column, just above the area chips, so it wears the app's configurable button colours and lines up with the other map controls
- Ship the desktop app for Windows and Apple Silicon macOS: the deploy commands now build a Windows MSIX (with an installer `.exe` and a portable `.zip`) and a signed macOS `.app` archive with an update feed, both from this Linux machine, alongside the existing Linux AppImage. The Windows packages install but do not start yet, and the macOS ones are untested: the packaged launcher hides the Windows system directories from MapLibre's native runtime, which is left to an upstream fix. The macOS build needs no extra tooling, and until the project has Windows and Apple certificates the packages are self-signed, so the Windows installer asks the user to trust the app's certificate first and macOS needs the usual "Open anyway" on first launch
- Move the Linux AppImage off the Android paths to `cdn.static.btcmap.org/builds/btcmap-beta.AppImage`, a stable name the updater can follow, while the Windows and macOS packages stay under `cdn.static.btcmap.org/desktop/<beta|release>/`

- Add icons to the profile screen: a leading icon on its username/password sections, on the saved-places, saved-areas, my-events, my-notes and uploaded-images buttons, and on the log-out button
- Move the saved places and saved areas lists off the profile page onto their own sub-pages, opened from buttons like the existing my-events, my-notes and uploaded-images ones, so the profile stays short; each list is capped at a readable width and centred on tablets and wide desktop windows
- Fetch the infrastructure dashboard from `GET /v4/dashboard/infra` instead of the `dashboard` RPC method, and add a "Top users (24h)" card listing the most active authenticated users
- Send the signed-in session token with every API request, not just the ones that require it, so the server can prioritize requests from logged-in users; signing up still sends no token, and sign-in keeps carrying the password
- Keep the desktop map composed across navigation, so returning to it from the settings or any other screen is instant instead of rebuilding the MapLibre map and showing a blank map for a few seconds
- Right-click the map on the desktop to add a place, event or note: the same choices the search field's action offers open at the clicked point, so the chosen form is positioned there instead of at the map centre
- Return straight to the map after adding a note — no "note added" confirmation — and switch to the notes filter so the new note is visible
- Centre and zoom the map when an event or a note is selected, as it already did for a place, so the selected marker is not left under the sheet or lost inside a cluster
- Dim the map behind every sheet (place, event, note and basemap POI) with the standard scrim instead of leaving it fully visible, so the map reads as non-interactive until the sheet is dismissed
- Sync the signed-in user's personal notes incrementally like the other tables: only the changes after the last cursor are fetched and soft-deleted notes are kept as tombstones, so a large note list is no longer re-downloaded whole on every sync, and the notes step now appears with its duration in the database screen's sync card
- Expand the infrastructure dashboard's cards in place instead of opening a dialog: a summed import row reveals its per-source breakdown, the API-call totals their top-10 lists, the Lightning balances their pending/confirmed splits, the sync success rate its runs, and each wallet its cache time and transactions; the iOS client row now uses the iOS icon
- Show a spinner in place of a toolbar's sync/refresh action while the work runs (the database sync and the infrastructure dashboard load) instead of leaving a disabled button, holding the same slot so the action does not shift
- Rework the database screen: list every table in one card with a compact rows/visible/deleted summary and, on tap, its full breakdown and newest update; add a matching Bundles card for the bundled snapshots; move the sync action into the toolbar and the sync card to the top; and flow the cards into columns on tablets and wide desktop windows
- Time every step of a full sync and show the last run's per-step durations, expandable from a "Last sync" row in the database screen's sync card
- Format map distances on the desktop with the app's locale and the metre/kilometre split, so a distance under a kilometre reads in metres as it does on Android instead of a hardcoded "0.5 km"
- Upgrade to MapLibre Compose 0.20.0: right-to-left and Arabic labels render correctly, an icon whose image arrives after its tile now appears, line patterns match the browser, locale-aware number formatting and feature queries are more accurate, and map interactions run more smoothly off the UI thread
- Hide the map's event-review button while no submissions are waiting, and refresh its count after a sync reports the events changed, so an emptied or filled queue appears without leaving the map
- Fix area managers never seeing the "Manage areas" settings row: the app checked a nonexistent `area_admin` role instead of the server's `area_manager`, so the row was hidden from exactly the users it is meant for
- Make the "Manage areas" screen geofence-aware: an account restricted to a set of areas now sees just those (of any type, since a geofence can name a country) and loses the search field the restriction makes pointless, matching the server's area-id geofence
- Add a "Manage users" item to the Admin settings section, shown only to admins and roots: it searches the server for users by name and opens a read-only record holding the id, name, roles, creation date, geofence (resolved to area names) and linked Nostr npub
- Edit a user's roles and geofence from their record: the roles dialog greys out the roles the caller may not change and the geofence dialog picks the areas by name, both following the server's permission policy — root may edit any non-root user (never assigning root) but not its own roles, and admin may only add or remove the event- and area-manager roles for a non-admin, non-root user and may edit its own or such a user's geofence
- Show a failed add-event, add-place or add-note submission in a dismissable dialog instead of a transient snackbar, so a message such as a geofence refusal can be read and screenshotted before it is dismissed
- Make a note's text selectable, so part of a long note can be selected and copied straight from the sheet
- Search for short queries in dense scripts: a CJK ideograph, a kana or a Hangul syllable now counts double toward the map search's minimum query length, so a two-character term like "肉饼" searches while "ab" stays too broad
- Add a change-icon action to the note sheet: tapping the note's icon opens the same icon search the add-note form uses, with the note's current icon selected, and saving it updates the note on the server, in the cache and on the map pin
- Make the map search's OpenStreetMap group local and nearest-first: the Nominatim query is bounded to the visible map, falling back to a global search when nothing is in view, its rows are sorted by distance, and clicking a result zooms to 18 and opens the basemap POI whose name matches, so a searched hotel opens its own sheet without a second tap
- Show a compass on the map whenever it is not facing north, centred under the search bar: it appears once the map is rotated and returns it to north when tapped (leaving any tilt in place), and it is drawn when the map reopens rotated even if map rotation is disabled
- Add an OpenStreetMap results group under the map search's local hits, fetched from Nominatim as the query changes and paced client-side to its one-request-per-second policy; tapping a result moves the map to it, both groups now carry headings (BTC Map and OpenStreetMap) with the local heading shown only when the remote group is present, and the results panel is taller so the new group is visible without scrolling
- Add actions to the basemap POI sheet for a feature BTC Map does not know: "It accepts bitcoins" opens the add-place flow and "Save as note" the note form, each pre-filled from the feature with its name, OSM category and position, and the sheet also links to that position on openstreetmap.org and to the iD editor there, since the basemap tiles carry no OSM element id; the sheet's field icons now share one colour and even spacing
- Cap and centre the add-place screen at a readable width on tablets and desktop windows, as the other forms are, and inset and round its positioning map to match the fields below it
- Tap a place the basemap draws — a bar, hotel or other OpenStreetMap point of interest that is not a BTC Map merchant — to open a small info sheet with its name in the app's language, its original-language name (Han names drawn with pinyin ruby over each character), its category and its coordinates; tapping either name copies it to the clipboard
- Add a "Manage place images" settings screen, shown in the Admin section to admins and roots: it lists the newest place uploads across every place, each with its thumbnail, its place, its uploader and its date, tapping a row opens the image full screen (swiping through the rest), and a moderator can delete spam
- Fix dates in the app following the device locale instead of the chosen language — a note's creation date rendered in the device language on an English app; every date now uses the Language setting
- Add edit and delete actions to the note sheet: a pencil beside the note's text edits its body, and a toolbar delete confirms first, then removes the note from the server, the cache and the map
- Fix the map opening with no merchants, events or exchanges drawn until the user first moved it: the initial viewport query ran before the map had rendered its first frame and bailed when the viewport was not ready yet, so it now waits for the first viewport
- Open a note tapped on the map in a bottom sheet, as places and events do, showing its text, its public/private visibility and its creation date instead of a plain dialog
- Fix the map sometimes reopening at an older camera on restart: the camera-change listener was restarted on every recomposition, and because MapLibre's event flow does not replay, the final change was dropped and never saved; the listener now stays subscribed
- Keep the selected place open when leaving the map for the report/verify screen (or boost or add-comment) and coming back: the place sheet reopens and the map recentres the pin above it, instead of dropping the selection and leaving the pin behind the sheet
- Make the desktop app's area screen offer offline map downloads like Android: a download action in its toolbar, the zoom/size dialog, the progress panel and delete, all backed by the same shared offline manager
- Cap and centre the report/verify, boost, add-comment and area bodies at a readable width on tablets and desktop windows, so they no longer stretch edge to edge; the report form also gets full-row reason selection, an inline submit spinner and a centred confirmation, matching the other forms
- Keep the map's marker filter when leaving the map and returning: the chosen kind (merchants, events, exchanges or notes) survives opening another screen and coming back, and only a fresh app start resets it to merchants
- Open an event tapped on the map in a bottom sheet, as places do, instead of pushing a separate screen; the sheet reuses the event screen's body without a second map
- Add a delete action to the event screen's toolbar for the event's submitter (while it is pending) or an event manager, admin or root: the privileged path soft-deletes any event through the `delete_event` RPC, the submitter's through `DELETE /v4/events/{id}`
- Fix a deleted event staying drawn on the map (and no longer clickable): the map's viewport cache now drops its features when a sync reloads them, so tombstones disappear
- Move the merchant sheet's directions and share actions into the header toolbar, leaving the BTC Map and OSM links in the overflow; on the desktop the overflow lays out inline rather than as a mispositioned dropdown, directions opens OpenStreetMap directions, and sharing confirms the copied link under the header
- Fix the app deleting its database when its schema version could not be read, for example while another process briefly held it locked: an unreadable database is now kept and the open fails instead, so a transient lock can no longer wipe the session, settings and cached notes
- Let the map search accept coordinates: typing a latitude/longitude pair (including a URL-encoded comma, as copied from a map link) offers a result that moves the map there
- Fix the desktop map's "find my location" button: on Linux the XDG portal's separate permission probe consumed GeoClue's single fix, so the tracking session that followed never received a location and the map never recentred; the app now grants the permission itself and lets the tracking session do the authorization, so the button finds the user
- Give the event screen Material 3 polish: its website is tappable and opens in the browser again, its date row carries the schedule icon, its zoom controls sit on a tonal container with accessible names, the map drops MapLibre's logo and attribution, the body is capped and centred on large screens, and the event's name is no longer duplicated under the top bar
- Add a Language setting that overrides the system language: it offers all 36 app languages plus "System default", applying immediately in Android and at the next launch on the desktop, and drives the whole UI including the string catalog, localized place and area names, opening hours, the API's language parameter and number formatting; the new strings are translated into every app language
- Add notes: choose "Add a note" from the map's add-location action to drop a note (public or private) at the map centre, pick the icon its pin wears by searching every Material Symbols icon the bundled font defines, and manage your notes — flip a note between public and private, or delete it — from a new "My notes" screen in the profile; the notes are cached locally and refreshed by the app's sync, are shown as their own marker filter alongside merchants, events and exchanges as never-clustered pins in the standard marker colours that open the note's text when tapped, and tapping a note's map banner in the profile returns to the main map centred on that note with the notes filter selected
- Stop the desktop basemap going blank over CJK regions such as mainland China: a glyph range the app does not bundle is now fetched from OpenFreeMap, and an empty range is served when that fails, instead of erroring, because MapLibre Native drops a whole tile whose glyph request fails
- Refresh the signed-in profile as the last step of the app-scoped sync, so a role granted or revoked on btcmap.org (event manager, area admin, admin) reaches the app's admin and manage-areas affordances without signing out and back in
- Add an "Allow map tilt" setting below "Allow map rotation", with both translated into every app language, and reset the saved rotation or tilt whenever the rotation or tilt setting is toggled, so a map left at an angle cannot stay stuck there once that movement is blocked
- Remember the map's rotation and tilt as well as its centre and zoom, so the app reopens at the same angle instead of snapping back to north and straight down
- Keep the current zoom when opening a place, zooming in to 15 only when the map is further out, so a place is not hidden inside a cluster while a close-up view is left undisturbed
- Rework the settings screen for Material 3 and large screens: group the rows under Map, Data and Admin headings with leading icons and dividers, cap and centre the settings and colours lists so a wide desktop or tablet window no longer stretches every row edge to edge, toggle a switch from anywhere on its row rather than only on the switch itself, and show a chevron on rows that open another screen
- Translate the Manage areas screen into every app language: its title, description, search field and empty/error strings were English-only, so all other locales fell back to English

- Add a "Manage areas" settings screen, shown only to area managers, admins and roots: it lists the cached communities with a search field, each row showing its icon and verification state, and orders never-verified areas first and then by the oldest verification date
- Add an area admin detail screen, opened from the manage-areas list: a non-interactive map fitted to the area's cached polygon above every field the cache holds, with URL values tappable
- Let area admins verify an area, stamping today's date, from the toolbar and from the verification-date field, and edit the area's name and description
- Cache each area's last verification date, re-seeding the area cache on upgrade, and re-bundle the areas snapshot to carry it
- Remove the dimming scrim over the map when a place is selected, so the map stays fully visible behind the place sheet
- Center a place in the map area left between the search bar and the place sheet when it is opened, instead of leaving it behind the sheet
- Cut the stutter when a place is opened: the database reads that ran on the UI thread now run in the background, marker images are only redrawn when new ones appear rather than on every map move, a large sync page is committed in smaller batches so it does not hold the database lock, and only the features near the viewport are sent to the map instead of everything loaded so far
- Remember the desktop map's last position and zoom, so it reopens where the user left it instead of always starting at Curaçao
- Keep the place sheet's photo row at a fixed height: a squared add-photo tile with a placeholder photo tile stands in while a place has no photos, so the row no longer jumps when the photos arrive
- Disable the place sheet's add-photo tile and show a spinner while a photo upload is in flight, and let the desktop app upload a place photo instead of ignoring the action
- Localize the desktop app: Android and the desktop now share one cross-platform string catalog, so the desktop follows the system language instead of always showing English
- Fix the map-style and verified-filter picker dialogs: the options now align with the dialog title, each row is a full-height tap target, a long list scrolls, the mouse-hover row highlight is gone, and the map style "Auto" now reads "Auto (system)"
- Get rid of the square hover the desktop map's area chips showed, painting it round to match the other map controls
- Show the desktop map's sync indicator again, and re-run the sync every time the map is entered rather than only at launch, so returning from a sub-screen refreshes the data
- Support large screens across the account flow: the signed-in profile and its edit forms stay in a centred column instead of stretching across a wide window, and the sign-in form is capped, headed and centred
- Label the account form's password-visibility control for screen readers, and keep its submit button tappable so the required-field messages appear
- Cap the map search field and its results at the place sheet's width and centre them, so they no longer stretch across a large screen
- Follow OS dark-mode changes in the running desktop app on Linux instead of keeping the launch-time theme until a restart
- Apply a map style change immediately instead of only after a restart: the map, its offline packs, the attribution line and the system-bar icons now all follow the newly picked style
- Fix the basemap rendering blank over regions whose labels need CJK or Hangul glyphs (for example Beijing or Seoul): the unbundled glyph ranges are fetched online, falling back to an empty range offline so the tiles still draw
- Show cities in the map's area chips, below countries and communities, and give cities a city-buildings icon in both the chips and the search results
- Jump straight to a search result instead of animating across the distance, and leave search mode once a result is picked
- Change the map search field's hint to "Places, events, areas"
- Hide the website row on the city area screen
- Move every screen into the shared Compose Multiplatform UI: the Android app now hosts one Compose root instead of the Views fragments, dialog fragments and XML layouts, so Android and the desktop render the same screens from `:ui`
- Show the area's header image as a plain header in the body instead of the collapsing toolbar
- Make the area screen's website address tappable, and list its upcoming events above the boosted merchants
- Tighten the area header's spacing: 8dp above the image, 16dp below when a description follows and 28dp before the website when it does not
- Stop the map camera from moving when the search field is focused
- Keep the map's add-location and settings actions hidden while a search query or its results are showing
- Rebuild the add-place screen on the shared Compose UI so Android and the desktop app render the same screen: a Material 3 top app bar, the map's merchant pin as the positioning pin and a confirmation state
- Fix the add-place screen showing the literal `location_on` text instead of the pin, the MapLibre logo and attribution pill, and a blank top bar
- Restore the add-place form's example hints, mark the required fields, chain the keyboard's Next key, show a spinner while submitting, scroll to the first invalid field and surface submit errors in a snackbar
- Float a hint over the add-place map so it is clear the map can be dragged to set the exact location
- Add an add-event screen on the shared Compose UI, mirroring add-place: a positioning map, name and website fields, Material 3 date and time pickers for the start and optional end, and a confirmation state. Submitted times are the event's local wall-clock time, with the zone resolved from its location
- Offer a choice of adding a place or an event when the map's add-location action is tapped, and submit events to the new `POST /v4/events` endpoint
- Add a "My events" screen to the profile: each submitted event is an outlined card with a full-width map preview, its date and review state, a duplicate action that opens a pre-filled add-event screen to repeat a recurring event, and, while pending, a revoke action that soft-deletes the submission. Fetched from `GET /v4/users/me/events` and ordered with the date closest to today first
- Add event review to the map for event managers, admins and roots: a right-side button badged with the number of pending submissions opens a queue where each event shows a map preview, its date and a clickable website link, and can be approved or rejected (`GET /v4/events?status=pending`, `PUT /v4/events/{id}/status`)
- Add an admin-only infrastructure dashboard, opened from a button on the map, showing live analytics (unique clients, places, imports, request logs, API calls, Lightning node, OSM syncs and wallets) with tap-to-open detail dialogs and a refresh action
- Let the account sign-in and sign-up forms be filled by password managers, and add a password visibility toggle
- Cap and centre the desktop account form's width, show a busy indicator while signing in, restyle its error message and drop the redundant sign-in hint
- Show a place's photos at full resolution in the viewer, captioned with the uploader's username
- Let users delete their own place photos from the gallery; admins and root may delete any
- Add an Uploaded images screen to the profile, listing the account's photos with a delete action
- Show the area's header image on the desktop area screen
- Align the area screen's Read more/Collapse button with the text above it
- Open the desktop map's area chips and search results on the shared area and event screens
- Fix a crash when an area screen renders a boosted merchant's expiry date
- Fix a crash when the map loads places and events whose API timestamp omits the zero seconds (`2025-02-03T00:00Z`)
- Fix a crash from concurrent database access, caused by the multiplatform database refactor dropping the shared connection's serialization lock
- Add a WebAssembly (wasmJs) target to the shared core, moving its database layer onto a suspending API
- Move the shared locale, number-formatting, locking and dispatcher services onto multiplatform code, groundwork for a future web target
- Move the shared date/time handling off java.time onto kotlinx-datetime, groundwork for a future web target
- Move the shared HTTP layer off OkHttp onto Ktor, groundwork for a future web target
- Move the shared core off Gson and java.io onto kotlinx.serialization and Okio, groundwork for a future web target
- Attach optional photo evidence when verifying or reporting a place
- Show a place's photos on the place screen, with a fullscreen viewer
- Let signed-in users upload photos to a place
- Restore the map's OpenStreetMap attribution line at the bottom of the screen
- Show the sync indicator above the map's marker filter buttons
- Restore the map controls' pre-rewrite sizes, colours and positions
- Open the place details sheet half-expanded on the map, so the map stays visible behind it
- Drop the redundant mini map from the place sheet opened from the map
- Stop a dismissed place from reopening when returning to the map
- Make the map honour the "Allow map rotation" setting
- Show the soft keyboard in the login, sign-up and change-password dialogs
- Bring the desktop settings screen to parity with Android, adding map style, colours, verification filter and database stats
- Seed the desktop app from the bundled snapshots, so it works offline on first run instead of downloading the whole history
- Open the desktop map at the default Curaçao view, matching the Android app, and follow the map centre in the activity feed
- Share the boost, payment, account, report and saved-items logic between the Android and desktop apps, so the desktop gains the same request timeouts and error handling
- Share the boost plans, saved-item name localization and database stats cards between the Android and desktop apps
- Move the add-place, report and account screens into shared Compose UI, so the desktop and Android render the same forms
- Move the profile, settings, colour and database stats screens into shared Compose UI
- Move the boost, comment and invoice-payment screens into shared Compose UI and generate invoice QR codes in shared code
- Move the Android settings, colour and event screens onto the shared Compose UI, dropping the colour picker library
- Move the Android add-place, report, account, comments, boost and add-comment screens onto the shared Compose UI
- Move the Android image-stats, place and area screens onto the shared Compose UI, and share the image-stats reader and area section loaders
- Move the Android database-stats screen, the activity-feed state machine, the offline-map dialog and the map sync/update controls onto the shared Compose UI
- Move the Android offline map packs, image-load stats and update check onto shared code, and drop the MapLibre Android SDK in favour of the shared Compose map runtime
- Show a place's photos at the top of its sheet, with an add-photo tile in the photo carousel, and make its phone, address, website, email and social links tappable
- Replace a place's Comments button with a Watch/Unwatch action, drop Save from its overflow menu and remove the separate comments screen
- Show a place's opening hours as a week, one line per weekday with today underlined, instead of the raw OpenStreetMap value
- Move the place action buttons directly below the photo carousel and give them icons
- Load and show a place's photos in the desktop place sheet, matching Android
- Rebuild the map search field on Material 3, with a spinner while a search runs and a message when it finds nothing
- Keep the map still when the keyboard opens, and stop it turning black behind the keyboard
- Draw boosted merchants in the settings' boosted marker colour on the area screen and in the search results
- Theme the app from the `#1F2D61` brand seed on Android and desktop, replacing the wallpaper-based dynamic colours
- Drop the fractional distance in search results beyond 10 km

## [1.2.0] - 2026-09-30

- Add global search, covering places, communities, conferences, etc
- Full offline mode support, including bundled world map
- Let users download high-res region maps for offline use
- Add community pulse screen, listing recent events
- Add community/country screen, showing description and maintainance issues
- Add optional auth
- Open btcmap.org place URLs in-app
- Support per-app language selection on Android 13+
- Simplify add location workflow
- Simplify verify/report workflow
- Speed up app startup
- Add human readable opening hours
- Manage saved places and areas
- Add personalized timeline based on watched places and areas
- Show boosted places at the top of matching search results with a rocket icon
- Improve payment flow reliability
- Add missing OSM attribution
- Add database and image manager diagnostics screen
- Bundle map styles as APK assets
- Render outdated merchants with reduced opacity and gray icons
- Filter out outdated (3+ years) places by default
- Show an in-app update notification on beta builds
- Greatly improve test coverage
- Bug fixes and performance improvements

## [1.1.0] - 2026-03-30

- Add Carto Dark Matter map style
- Display current country and nearby communities on the map
- Enable map rotation
- Display localized place names
- Improve opening hours display and translation
- Improve clustering
- Make adaptive color scheme opt in, default to website colors
- Improve payment flow
- Add support for many new languages
- Improve testability and test coverage

## [1.0.0] - 2025-11-06

- Add map style picker
- Show Bitcoin-related events and meetups
- Split map objects into 3 groups (merchants, events, exchanges)
- Improve boost/comment payment flow
- Add LINE links (popular in Thailand)
- Implement full theming support
- Support Material 3 Expressive Colors
- Switch to v4 API
- Add Slovak translation
- Improve Czech translation
- Improve Spanish translation
- Improve Polish translation
- Improve Portuguese translation
- Improve Brazilian translation

## [0.9.2] - 2025-01-25

- Add merchant boosts
- Add comments screen
- Speed up element search within an area
- Show user location marker
- Improve Material theme support
- Remove Google blob from APK
- Show more info on deleted elements
- Add Polish translation
- Add Brazilian translation
- Fix issue with reports
- Fix issue with distance units
- Fix crashes under certain conditions

- Allow users to post merchant comments
- Fix issue with cold sync
- Add special icon for debug builds
- Improve error handling

## [0.9.1] - 2025-01-18

- Allow users to post merchant comments
- Fix issue with cold sync
- Add special icon for debug builds
- Improve error handling

## [0.9.0] - 2025-01-13

- Switch to vector maps
- Change marker colors in light mode
- Fix verification reports

## [0.8.0] - 2024-10-24

- Show place comments
- Hide ATMs by default
- Show places offering delivery
- Migrate to faster and more efficient v3 API

## [0.7.3] - 2024-05-03

- Bundle the latest data snapshots
- Remove sync progress indicator from the map screen
- Add place directions
- Add share location button
- Add companion app warnings for the minority of places which require it
- Fix crashes during sync

## [0.7.2] - 2024-04-26

- Notify user of new places nearby
- Perform daily sync in background
- Handle API rate limiting

## [0.7.1] - 2024-03-17

- Fix issue with deleted places not being shown in a change log
- Fix issue with date format
- Warn the users about outdated places

## [0.7.0] - 2024-02-18

- Show community meetup locations
- Show community description, if available
- Add area issues screen
- Change default location to Curacao
- Zoom to current location
- Enable search by localized place categories
- Show percentage of verified places
- Show days since verified
- Add Portuguese translation
- Show place images, when available
- Hide deleted reports
- Show issues count on area screen
- Let debug builds coexist with the release builds

## [0.6.6] - 2023-06-06

- Allow users to hide ATMs permanently in settings
- Update verify link to single id param
- Change status bar color when place view is expanded
- Add more validations
- Improve Greek translation
- Improve German translation

## [0.6.5] - 2023-04-24

- Fix issue with sync status reporting
- Improve search
- Improve dark mode support
- Show translated place names, when available
- Improve French translation
- Improve Russian translation
- Improve Spanish translation
- Improve Thai translation

## [0.6.4] - 2023-04-09

- Add dark tiles
- Speed up initial sync
- Show last sync date in settings
- Improve Turkish translation

## [0.6.2] - 2023-03-04

- Add incremental sync
- Show sync indicator
- Update donation info

## [0.6.1] - 2023-02-05

- Fix issue with out of sync cache
- Improve place picker animation
- Cache downloaded images
- Speed up communities screen
- Speed up community screen
- Order places by verification date
- Use polygon bounding box when selecting communities

## [0.6.0] - 2023-01-20

- Show community reports
- Show more precise community bounds, when available
- Show boosted places
- Update search bar

## [0.5.10] - 2022-11-22

- Show more verification tags
- Prettify charts

## [0.5.9] - 2022-11-10

- Improve payment flow
- Fix issue with event parsing

## [0.5.7] - 2022-11-09

- Bring back 32-bit ARM support
- Add pay with Pouch button
- Exclude certain users and bots from the leaderboard

## [0.5.6] - 2022-11-05

- Speed-up sync
- Enable Brotli compression
- Upgrade Material components

## [0.5.5] - 2022-11-03

- Fix cluster placement
- Fix app freezes
- Reduce APK size

## [0.5.4] - 2022-11-01

- Change place icon style
- Show more icons

## [0.5.3] - 2022-10-30

- Fix issue with clustering
- Add verify place button
- Prettify social links

## [0.5.2] - 2022-10-29

- Improve clustering

## [0.5.1] - 2022-10-26

- Show more contact details
- Improve dynamic theme switching

## [0.5.0] - 2022-10-25

- Connect OpenStreetMap account (optional)
- Add built-in tag editor

## [0.4.13] - 2022-10-23

- Show more contact methods
- Prettify links
- Allow users to go back to search results
- Save scroll position on taggers screen
- Fix issue with Australia

## [0.4.12] - 2022-10-22

- Show community contact details
- Speed up community screen
- Show last verification date for every place

## [0.4.11] - 2022-10-19

- Speed up map
- Allow users to report outdated places
- Switch to new areas API
- Fix a few bugs

## [0.4.10] - 2022-10-17

- Speed up events loading
- Show Facebook links
- Don't count deleted events
- Speed up area screen
- Show area icons
- Make user edits clickable

## [0.4.9] - 2022-10-15

- Speed up sync
- Re-design pin clusters
- Save scroll position on recent changes screen
- Speed up recent changes loading
- Show pins on place screen
- Sort communities by distance
- Add more place actions

## [0.4.8] - 2022-10-14

- Show last verification dates

## [0.4.7] - 2022-10-13

- Add element screen
- Improve screen transitions
- Re-arrange menu items
- Change event timeline icons
- Fix a few minor bugs
- Include all contributions made by Bill on Bitcoin Island

## [0.4.6] - 2022-10-13

- Flush users cache

## [0.4.5] - 2022-10-12

- Add user profile screen
- Add area screen
- Remove sync indicator
- Improve location permissions handling
- Speed up sync

## [0.4.4] - 2022-10-11

- Fix signature

## [0.4.3] - 2022-10-11

- Prettify charts
- Speed up DB queries to make all screens instantly loadable

## [0.4.2] - 2022-10-10

- Prettify charts
- Add top mappers screen
- Make areas selectable
- Cache areas
- Cache users
- Cache events

## [0.4.1] - 2022-10-08

- Add OSM link on element screen
- Hide deleted places
- Add more icons
- Don't show countries on communities screen

## [0.4.0] - 2022-10-07

- Show daily reports in offline mode
- Add OSM attribution
- Make element events clickable
- Bug fixes and performance improvements

## [0.3.11] - 2022-10-06

- Improve LNURL parsing

## [0.3.10] - 2022-10-06

- Add Lightning tips
- Re-design latest changes screen

## [0.3.9] - 2022-10-05

- Save last location
- Make icons easier to click

## [0.3.8] - 2022-10-05

- Add communities screen
- Change default location

## [0.3.7] - 2022-10-04

- Add trends screen
- Simplify donation flow
- Fix minor issue with navigation

## [0.3.6] - 2022-10-04

- Add themed pins
- Add dark map
- Add settings screen
- Speed up search
- Speed up sync

## [0.3.5] - 2022-09-16

- Change launcher icon
- Provide monochrome icon
- Introduce minimal sync interval
- Change pin appearance

## [0.3.4] - 2022-09-04

- Highlight LN-enabled places
- Sync elements every time the map is shown

## [0.3.3] - 2022-07-11

- Add more place icons
- Show Lightning-enabled places
- Fix issue with pin size

## [0.3.2] - 2022-06-09

- Provide self-signed APK for each release
- Provide self-signed APKs for latest commits
- Add more icons
- Minor bugfixes

## [0.2.0] - 2022-05-27

- Add dark mode support for map pins
- Shrink APK size
- Cluster pins in dense areas
- Support bundled data (optional)
- Add more place icons
- Improve sync

## [0.1.0] - 2022-05-14
