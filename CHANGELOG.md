# Changelog

## 0.38.0

### Added: Open a studio or network from a title

- On a title page, press Right from the tags to reach the studios (networks on series), and OK to see everything from that studio. Back returns to the same studio. Each studio now has its own line, and long lists are shown in full. Requested in #30.

### Added: "Hide Requested Media" from Seerr

- When this option is on in Seerr, SeerrTV now leaves out titles that have already been requested, as it already does for available and blocklisted ones. Requested in #28.

### Added: Filter and sort an actor's titles

- At the top of an actor's or crew member's page, choose All, Movies or Series as in the Seerr web app, and sort by Most Voted, Newest or Oldest. Requested in #29.

### Changed: An actor's best-known titles come first

- Titles on an actor's or crew member's page are now ordered like the Seerr web app, with the most-voted first. Choose Newest for the previous order. Someone with several roles in one title is listed once, with all the roles.

### Changed: Crew work comes first for directors and writers

- On the page of someone not mainly known for acting, the Crew row is now above the row of titles they appear in, as in the Seerr web app. That row is now called "Appearances" instead of "Known For".

- Down from the top bar now goes to the filter and sort choices instead of skipping to the titles.

### Fixed: Sorting series by title

- Sorting the Series page by title showed the most popular series instead. It now sorts by title.

### Fixed: Back to an actor's page lost your place

- After opening a title from the Crew row, Back went to the Known For row (now Appearances). It now returns to the title you opened.

### Fixed: Posters behind the clock on an actor's page

- With the lower row of titles selected, the posters above it showed behind the clock and the top buttons. Each row now moves fully to the top of the page when you reach it.

### Fixed: Title details jumped when scrolling down to the cast

- **Symptom** – On titles with many tags or a long list of studios, one press of Down moved almost a full screen, so part of the page was never shown.

- **Root cause** – Moving to the cast always put its heading at the top of the screen, no matter how far away it was.

- **Fix** – The page now moves only as far as needed to show what you selected. When the next row is more than a screen away, Down scrolls half a screen at a time until you reach it. Up works the same way.

## 0.37.0

### Changed: Home and details are easier to read from the couch

The layout, colours and status icons now follow the Seerr web app more closely, adjusted for a remote and viewing distance. Suggested in #26.

- **Home header** – Shows the title with its year, genres, rating and status in words. Long titles shrink to stay on one line where they fit, which leaves room for three lines of description.

- **Home rows** – The row you are on stays at the top, right under the header. The other rows fade back.

- **Posters** – The focus ring sits just outside the poster with a dark gap. Status icons are larger and solid, and pending titles show a yellow bell.

- **Title details** – The poster, status, title and one row of buttons are at the top, with the facts box on the right. The title stays in view as you scroll down. HD and 4K requests are separate buttons, and the icon buttons show their name when selected.

- **Refresh hint** – "Press up to refresh" has its own space above the top bar, and only while it is needed.

### Changed: More space at the edges of the screen

- Home, title details, Movies, Series, search, Settings and the slide-out panels keep 48dp clear at the sides, for TVs that cut off the edges of the picture. Home and title details also keep 27dp clear at the top. Posters are slightly smaller, so six still fit in a row.

### Fixed: Watchlist titles on home were missing details

- **Symptom** – In the watchlist row, some titles showed no description, year or status.

- **Root cause** – The server's watchlist lists only the title and its type. SeerrTV looked up the poster and backdrop, but not the rest.

- **Fix** – SeerrTV now fills in all the details from the same lookup, with no extra requests.

### Fixed: Title details and backdrop did not follow custom sliders

- **Symptom** – On the home screen, moving along a custom slider added in Seerr (for example a streaming service row) left the title, overview and backdrop at the top on the last card of a built-in row. Reported in #27.

- **Root cause** – The details area and backdrop read the selection of the built-in rows, which does not change while a custom slider has focus.

- **Fix** – When a custom slider has focus, both now read the focused card directly. Built-in rows work as before.

- **Verified** – On a TV-sized Android emulator with a test server: title, overview and backdrop follow the focused card on a movie streaming service slider, and when moving between custom and built-in rows.

### Fixed: Back from a title opened in a custom slider went to another row

- **Symptom** – Opening a title from a custom slider and pressing Back put focus on a built-in row instead of the card you opened.

- **Root cause** – The position in a custom slider was forgotten when another screen opened, and returning to the home screen always focused a built-in row.

- **Fix** – The position is now kept, and Back returns to the same card. If that slider is no longer there, focus goes to a built-in row as before.

- **Verified** – On the same emulator: Back returns to the opened card on a custom slider and on a built-in row.

### Fixed: Sign-in failed on servers with CSRF protection on

- **Symptom** – With **Enable CSRF Protection** turned on in the server's network settings, signing in with a local, Plex, Jellyfin or Emby account was rejected.

- **Root cause** – With this setting on, the server accepts a sign-in only if it carries a token the server handed out earlier. SeerrTV sent the sign-in without one.

- **Fix** – When the server rejects a sign-in for this reason, SeerrTV gets a token and sends the sign-in again. Detecting the server type had the same problem and is fixed the same way. Servers with the setting off see no change.

- **Verified** – On the same emulator, signing in as a local user to a test server that enforces CSRF tokens. Automated tests cover the setting on, the setting off and a wrong password.

### Fixed: Adding the same user again created a duplicate profile

- **Symptom** – Using "Add profile" to sign in as someone already on the list added a second, identical profile.

- **Cause** – SeerrTV always added a new entry and never checked whether that person on that server was already saved.

- **Fix** – SeerrTV now updates the saved profile and switches to it, keeping its PIN and settings. Different people, and the same person on different servers, still get their own profiles. Duplicates that already exist are not removed; delete the extra one under User profiles.

- **Verified** – On a Google TV emulator: adding the same test user twice keeps one profile, also after backing out of setup in between, and a user with the same ID on another server gets a separate one.

### Fixed: Home kept the old rows after switching to a profile on another server

- **Symptom** – After switching between profiles on two different servers, the home screen could keep showing the previous profile's rows, including its watchlist. The same could happen after deleting a profile and choosing another. Settings also kept showing the address of the last server that was set up, whichever profile was active.

- **Cause** – SeerrTV refreshed the rows only when the user's ID changed. IDs repeat between servers: the first admin is ID 1 on each of them. After deleting a profile, the app also went straight to the home screen without the full sign-in that loads the new user and their permissions.

- **Fix** – The server now counts too, so switching servers always reloads the home screen. Every profile change now goes through the full sign-in, also after deleting one. Settings reads the address from the active profile.

- **Verified** – On a Google TV emulator: switching between user 1 on one server and user 1 on another replaced every row with the new server's titles, when switching, adding a profile, and choosing another after deleting one.

### Fixed: Certificate error when the server moved to HTTPS while the app was open

- **Symptom** – If the server started using a self-signed certificate while SeerrTV was open, for example after its `http://` address began redirecting to `https://`, opening a title showed a technical error. The question whether to trust the certificate appeared only after restarting the app.

- **Root cause** – The app asked about untrusted certificates only while starting and during setup.

- **Fix** – It now asks as soon as your server presents an untrusted certificate, on any screen. After **Trust and continue**, SeerrTV signs in again and reloads. After **Cancel**, it asks again when you open another screen.

- **Verified** – On a TV-sized Android emulator, with an `http://` server that began redirecting to `https://` while the app was open: trust, Cancel and Back all work, and titles load after trusting.

### Fixed: Removing a 4K title could delete the HD copy

- **Symptom** – In the panel of a 4K request, **Remove from Radarr** or **Remove from Sonarr** removed the HD copy and its files instead of the 4K one. It also cleared everything the server knew about the title, HD and 4K. If the server refused, nothing on screen said so. After a removal, OK could open the title you had just left rather than the highlighted one.

- **Root cause** – SeerrTV did not tell the server which copy to remove, and the server then picks HD. At the same time, it asked the server to erase the whole title, even when the removal had failed. Removing also moved the highlight to the first poster, while the header and OK stayed on the old position.

- **Fix** – SeerrTV now names the HD or 4K copy and removes only that, as the Seerr web app does. If the server refuses, a message says nothing was deleted. The highlight, header and OK now always point to the same title. A title with one copy deleted and the other still there shows the status of the one that is left.

- **Verified** – On a Google TV emulator against a test server: removing a 4K movie, a 4K series and an HD series each left the other copy alone, and a refused removal showed the message and changed nothing.

### Security: Plex sign-in details were written to the device log

- **Symptom** – Signing in with Plex wrote Plex's replies, including the account token, to the Android system log. Other apps cannot normally read that log, but a computer connected for debugging can, and it can be included in a bug report.

- **Fix** – SeerrTV no longer logs the replies, the PIN code or its Plex client ID, and leaves them out of error messages.

- **Verified** – On a Google TV emulator against Seerr 3.5.2: a complete Plex sign-in leaves no token, PIN code or client ID in the log.

## 0.36.3

### Fixed: The 4K Request button made an HD request

- **Symptom** – With separate 4K Radarr or Sonarr servers, a title already available or requested in HD shows a single **4K Request** button. Pressing it showed the HD server's quality profile and, with folder selection on, the HD server's folders. Sending it did nothing visible, and the title could still be requested in 4K in Seerr. Reported in the SeerrTV Discord.

- **Root cause** – The button's label and what it did on press were decided separately. The label correctly showed 4K when only 4K could be requested, but pressing the single button always opened an HD request, which went to the HD server for a title that was already in HD.

- **Fix** – Both now use the same rule. A single button labelled 4K opens a 4K request, with the 4K server's profiles and folders. Titles that show separate HD and 4K buttons were not affected and work as before.

- **Verified** – On a Google TV emulator against Seerr 3.5.2 with separate HD and 4K Radarr servers: on a movie already available in HD, **4K Request** sent a 4K request to the 4K Radarr with its 4K profile.

## 0.36.2

### Fixed: A title with an open issue showed an error instead of its details

- **Symptom** – Opening a movie or series that had an issue reported on it showed red text ("Fields [problemSeason, problemEpisode] are required…") instead of the details screen.

- **Root cause** – In a title's details, Seerr lists its issues without the season and episode fields. SeerrTV required both, so reading the details failed.

- **Fix** – Both fields are optional now. When they are missing, SeerrTV uses 0, the value Seerr itself uses for a movie.

- **Verified** – On a Google TV emulator against Seerr 3.5.2: a movie with an open issue opens normally and shows **View Issues**, and the issue panel lists the issue.

### Fixed: A comment with a common issue and your own text failed to post

- **Symptom** – In **Add Comment**, picking one of the common issues and also typing a comment failed: the server rejected it and the comment was never added.

- **Root cause** – SeerrTV puts the common issue and your text on two lines and built the request by pasting the text into it by hand. The line break, a quote or a backslash made the request invalid, so the server rejected it.

- **Fix** – The request is now built by the JSON library, which escapes any text correctly. The Plex sign-in request is built the same way.

- **Verified** – On a Google TV emulator against Seerr 3.5.2: a comment with a common issue and typed text is added, and the dialog closes back to the issue panel.

### Fixed: Spacing in the issue panel

- **Symptom** – The issue card read "Opened3 minutes agobymoem888", and the **Cancel** and **New Issue** buttons touched.

- **Fix** – The parts of that line are spaced apart, and the two buttons have the same gap as in the other issue dialogs.

### Changed: Security and sign-in

- **Change** –
  - Your API key, session cookies and Cloudflare Access keys are only sent to your server. If your server redirects to a different host, for example a sign-in portal, they are removed from that request.
  - Images get your credentials only when their host is exactly your server. Before, a host that merely started the same way, such as 10.0.0.12 for a server at 10.0.0.1, got them too.
  - The app's data is no longer included in Android device backups, because it holds your server credentials.
  - Logs no longer contain your username, display name or cookie values.
  - When your session expires, only a 401 or 403 answer signs you in again, and requests that fail together share one sign-in. Before, an error message that only mentioned words such as "login" could make SeerrTV send the same request twice.
  - The issue panels no longer re-check their focus ten times a second while open.

## 0.36.1

### Fixed: Streaming-service rows on the home screen failed to load

- **Symptom** – On Seerr 3.5.2, home-screen rows that the server admin had set up for a streaming service (for example Filmin in Spain) showed an error instead of titles. The other rows loaded normally. Reported in [#24](https://github.com/devmesh-git/seerrtv/issues/24).

- **Root cause** – The server stores such a row as a region and its providers, for example `ES,63`. SeerrTV sent that whole value as the provider list and never sent the region, so the server got an invalid provider list and rejected the request.

- **Fix** – SeerrTV splits the value the way Seerr's web app does and sends the region and the providers separately.

- **Verified** – On a Google TV emulator against Seerr 3.5.2: a Movie Streaming Services row for Filmin in Spain now loads its titles, and the other home rows still load.

- Credits to [@Gerico-xy](https://github.com/Gerico-xy) for the report.

## 0.36.0

### Changed: HTTPS certificates are checked again

- **Change** – Connections to your server, and the posters and images it serves, now use Android's normal certificate and hostname checks. Before, SeerrTV accepted any certificate, so anyone on the network path could pose as the server and read your sign-in. The in-app updater always uses the strict checks.

- Credits to [@oudehinken53-ship-it](https://github.com/oudehinken53-ship-it) ([#23](https://github.com/devmesh-git/seerrtv/pull/23)).

### Added: Trust a self-signed certificate

- **Change** – If your server's certificate isn't trusted by Android, for example a home server with a self-signed certificate, SeerrTV asks before connecting, like a browser does. The prompt shows who the certificate was issued to, when it expires and its SHA-256 fingerprint. Choose **Trust and continue** to connect. Nothing needs to be installed on the TV. The certificate is trusted only for that server, and only that exact certificate: if it changes, SeerrTV asks again. The prompt appears in setup, in browser setup and when the app starts.

### Added: Trusted certificates in Settings

- **Change** – Settings has a new **Trusted certificates** entry that lists every certificate you chose to trust, with its server, who it was issued to, when it was added, when it was last used and when it expires. Expired certificates are marked. Press OK on one to remove it, and SeerrTV asks again the next time that server uses it. Connections already open can keep using a removed certificate for a few minutes.

### Fixed: "Authentication Failed" when the server was down

- **Symptom** – When the server couldn't be reached at all, the start screen said "Authentication Failed: Your credentials are not valid", with the raw error in red under it. Each **Try Again** added another copy of the red line. A server set up by IP showed with a stray slash, such as "/10.0.2.2:8443".

- **Root cause** – The start screen used the credentials dialog for every connection failure, and it added the error as a new line each time without removing the old one. The slash comes from how Java prints an address with no hostname.

- **Fix** – A connection failure now shows **Connection Failed** and says the server couldn't be reached, with the technical error in small text in the dialog instead of red text under it. Try Again clears the old error. The stray slash is dropped when there is only an IP; with a hostname the address still shows as host/IP.

- **Verified** – On a Google TV emulator with the server stopped: the dialog, then Try Again, shows one error and an IP address with no slash. With the server back, Try Again continues to the certificate prompt and then home.

## 0.35.3

### Fixed: Movies and Series lost their place after opening a title further down

- **Symptom** – On the Movies or Series grid, opening a title below the first page of results and pressing Back did not return to it. The grid jumped back to the end of the first page with no card selected. Titles on the first page were restored correctly. Reported in [#20](https://github.com/devmesh-git/seerrtv/issues/20).

- **Root cause** – Coming back from the details screen re-ran the effect that loads the grid, so it loaded page 1 again and replaced every page already loaded. The saved position was then past the end of the list, so the restore reset the selection to the first card, which was off screen.

- **Fix** – On the way back from details, the grid keeps the list it already has, with all its pages, when it is still that screen's list. It only reloads when the list is gone, for example after a keyword or genre page reused it.

- **Verified** – On a Google TV emulator: Movies row 13 and Series row 12, open a title, Back, the same card is selected in the same place. Scrolling on from there still loads the next pages, a card on the first page is still restored, and opening Movies or Series fresh from the top bar starts at the top.

- Credits to [@lorenzooah](https://github.com/lorenzooah) for the report, the root cause and the fix.

## 0.35.2

### Added: Russian

- **Change** – SeerrTV is now available in Russian. It covers every string in the app, and Russian can be picked as the app language and as the discovery language in Settings. "Russian" is also added to the language list in the eleven existing languages. Russian as the discovery language uses Russia's release dates.

- Credits to [@Hellzeg](https://github.com/Hellzeg) ([#21](https://github.com/devmesh-git/seerrtv/pull/21)).

### Fixed: Long words broke or ran together in buttons and menus

- **Symptom** – With a longer language such as Russian: the Request button on the details screen and in the request popup split the word over two lines ("Запроси / ть"), and in Settings and the request popup a menu entry ran straight into its value with no space ("ДиагностикаПроблем не…").

- **Root cause** – The buttons let their label wrap, and a single word too long for the button is broken mid-word. The menu rows put the value right after the title with no gap, and in Settings the title was not shortened when space ran out.

- **Fix** – A button label that is one word stays on one line and shrinks just enough to fit. Labels with more than one word still wrap. Menu rows keep a gap between title and value. In Settings a short value such as "US" always shows in full, a long value is cut off with "…", and the title shortens only if it must.

- **Verified** – On a Google TV emulator in Russian: Settings, the details screen and the request popup. In English the same screens look as in 0.35.1.

### Fixed: "Free" on root folders was in English

- **Symptom** – In the request popup's folder list, the free space under each root folder read "… free" in every language except Italian.

- **Fix** – Translated in German, Spanish, Estonian, French, Hungarian, Japanese, Dutch, Portuguese and Chinese. Every language now has every string.

## 0.35.1

### Added: Italian

- **Change** – SeerrTV is now available in Italian. It covers every string in the app, and Italian can be picked as the app language and as the discovery language in Settings. "Italian" is also added to the language list in the ten existing languages. Italian as the discovery language uses Italy's release dates.

- Credits to [@gstorelli](https://github.com/gstorelli) ([#17](https://github.com/devmesh-git/seerrtv/pull/17)).

## 0.35.0

### Added: Download progress on posters and a live Requests row

- **Request** – [#18](https://github.com/devmesh-git/seerrtv/issues/18) asked for a way to follow downloads from the TV, without opening Seerr, Radarr or Sonarr on another device. Download status was already shown on the media details screen and in the request popup, but only there, so it was easy to miss. [#19](https://github.com/devmesh-git/seerrtv/pull/19) proposed a separate Downloads screen with its own entry in the top bar. That PR is not merged: this release takes a smaller approach that shows the same information where requests already are. Thanks to [@eaqueiroz](https://github.com/eaqueiroz) for the issue and the PR. Its handling of season packs and progress values informed this one.

- **Change** –
  - A poster with an active download shows a progress pill (bar and percentage) along its bottom edge, in any row that carries the data: Recent Requests, discover rows and search. Purple is a regular download, blue a 4K-only one. The pill is solid so it reads over any poster. It is hidden on the poster in the request popup and on the media details screen, where the full download bar is already shown.
  - A season pack is listed by Seerr once per episode with one shared `downloadId`. Its bytes count once. `DownloadStatus` now also reads Seerr's `downloadId` and `episode` fields.
  - When the Recent Requests row loads, downloading titles are moved to the front. Everything else keeps the server's order.
  - While home is on screen, the Recent Requests row keeps itself current:
    - It re-reads `request?filter=processing` every 15 s while something is downloading and every 30 s otherwise. Download progress is updated in the cards in place, without reloading the row, so focus stays on the same card.
    - It also reads the newest request and the total count (`request?filter=all&take=1&sort=added`). A request made or deleted anywhere else, such as the web app or another device, reloads the row on the next check, with downloading titles first. This happens even while the row is focused, so it always shows Seerr's current requests.
    - A download that the row doesn't hold yet also reloads it.
    - A title that leaves the processing list has its status fetched once, so the card switches to Available (or clears its pill) on its own.
  - One cadence (`DownloadPolling`) is shared by the Recent Requests row, the media details screen and the request popup. Seerr refreshes download data once a minute (its download-sync job), so polling faster would only repeat the same numbers.
  - It uses Seerr's existing request API only. Nothing connects to Radarr, Sonarr or a download client directly.

### Fixed: Download progress in the request popup never moved

- **Symptom** – With the request popup open on a downloading title, the percentage and the poster stayed at whatever they showed when it opened.

- **Root cause** – The popup drew both from the details it was handed when it opened. Its `MediaDownloadStatus` was given no view model, so it polled through a separate Hilt instance into a cache that nothing on screen read.

- **Fix** – The popup follows the shared poller's details for its title (`SeerrViewModel.liveMediaDetails`) and passes the screen's own view model. The poller's first cycle only reuses details fetched in the last 5 s, so a popup opened from details preloaded a minute earlier no longer starts behind the card it was opened from.

### Fixed: The details screen checked downloads every 2 minutes

- **Symptom** – With a download running, its progress on the details screen or in the request popup could lag by up to 2 minutes.

- **Root cause** – The shared poller chose its interval from `_currentMediaDetails`, which is whichever title home or details showed last, not the title being polled. For the request popup that was a different title, so it fell back to the 120 s interval for titles with nothing in progress. It also only counted regular downloads, so a 4K-only download got the slow interval.

- **Fix** – The interval is chosen from the polled title's own cached details, and a download in either tier counts.

### Fixed: Home rows did not redraw a card whose content changed

- **Symptom** – A card whose data changed while it stayed in place kept its old look until the app was restarted. For example, its status icon did not change, and download progress newly added for it did not appear.

- **Root cause** – `EnhancedMediaCarousel` kept a snapshot of the row and rebuilt it only when the item count or the cards' IDs and positions changed. New data for the same cards was ignored.

- **Fix** – The snapshot is also keyed on the items themselves. Lists compare element by element, so a row whose content is unchanged still reuses its snapshot.

## 0.34.2

### Fixed: The first card in a home row ended up half off screen

- **Symptom** – On the home screen, scrolling right far enough that a row moved, then going back left to the first item, could leave the row shifted part-way: the first card was selected but half of it sat off the left edge of the screen. It stayed like that until the row was scrolled again. Fast D-pad presses made it more likely.

- **Root cause** – 0.34.0 made carousel scrolls cancellable, so a newer key press stops the animation started for the previous one instead of the two fighting. A cancelled animation can stop between two cards. Both "already in place?" checks in `EnhancedMediaCarousel` compared only `firstVisibleItemIndex` with the target. Stopped part-way into card 0, the row reported index 0, the target for the first card was 0, so the scroll that would have settled it was skipped.

- **Fix** – The checks also require `firstVisibleItemScrollOffset == 0`. A row left on the right index but shifted is scrolled back into line on the next press.

- **Verified** – On a Google TV emulator: in Recently Added, eight presses right then eight left, and two rounds of ten right/eleven left sent as fast as `adb` can, each ended with the first card fully on screen. The log shows the cancelled scrolls (`Scrolling from 7 to 4 … 7 to 0`) settling at 0.

### Fixed: A new person page kept the previous person's position

- **Symptom** – Scrolling through a person's Known For or Crew row, going back, and opening a different person opened the new page with the same item selected and the row scrolled as far as on the previous person, instead of starting at the first item.

- **Root cause** – `PersonViewModel` is shared by every person page, and `loadPersonData` already resets the positions when the person changes. But `PersonScreen` copied the ViewModel's focus and row positions into its own state as it composed, before the reset ran. Its sync effect then saw its copy differ from the freshly reset ViewModel and wrote the previous person's positions back.

- **Fix** – `PersonScreen` only restores the ViewModel's saved state when it belongs to the same person (returning from one of their titles). For a different person it starts at the first item of each row with the overview focused.

- **Verified** – On a Google TV emulator: Anne Hathaway's Known For scrolled 12 items, back, Dakota Johnson opens on her first item. Scrolling Dakota Johnson to item 10, opening that title and pressing Back still returns to item 10.

### Changed: Dependency updates

- Kotlin 2.4.20 → 2.4.21
- kotlinx.serialization 1.11.0 → 1.12.0
- AndroidX Core KTX 1.19.0 → 1.19.1
- Error Prone annotations 2.50.0 → 2.51.0
- Gradle 9.7.1 → 9.8.2
- Gradle Versions Plugin 0.64.0 → 0.66.0

Navigation Compose stays on 2.9.8: 2.10.2 still requires `minSdk` 24 (the manifest merge fails against it), and this app supports API 23.

## 0.34.1

### Fixed: Play on Plex opened the Plex Home screen instead of the title

- **Symptom** – On a Plex-backed server, pressing **Play on Plex** on an available movie or series launched the Plex app, but Plex stayed on its For You / Home screen. No details page opened and nothing played. Nothing was shown in SeerrTV either, because the launch itself succeeded.

- **Root cause** – The link was built as `plex://server://<serverId>/com.plexapp.plugins.library/library/metadata/<ratingKey>`. Recent Plex for Android TV builds (checked on 2026.20.0) no longer act on that form, and they ignore the Overseerr-style `plex://preplay/?metadataKey=…&server=…` form too. The intent still reaches Plex's `MainActivity`, which is why `startActivity` reported success. SeerrTV's link had not changed since 0.26.3; it stopped working when Plex rolled out its new Android TV app (reported on the Plex forum from 2026.19.1).

- **Fix** – New `PlexDeepLink` builds `plex://libraries/<serverId>/unmatched/%2Flibrary%2Fmetadata%2F<ratingKey>` for movies and `plex://libraries/<serverId>/unmatched/tv/%2Flibrary%2Fmetadata%2F<ratingKey>` for series. Both open the item's details page. The server id and rating key are still read from the same Seerr fields, so no extra request is needed. It stays a pure function (no `android.net.Uri`) so it can be unit tested on the JVM, and `PlexDeepLinkTest` pins the format for both media types.

- **Limitation** – Plex has no supported way to start playback from an outside link, so the button lands on the title's page and the user presses Watch. `android.intent.extra.START_PLAYBACK` is still sent, but Plex does not act on it.

- **Verified** – On a Google TV Streamer with Plex 2026.20.0, against a Plex-backed Seerr: **Play on PLEX** on an available movie opened its details page both with Plex already open and after force-stopping Plex. On an available series, Plex showed its profile picker first and then opened the series page. On a Google TV emulator without Plex, a stand-in app registered as `com.plexapp.android` received the new links with the same server id and rating key as before, and with no Plex installed the "Plex app not found" message still appears. The 0.34.0 Play Store build opened Plex on its Home screen.

- Credits to [@OliverBokan](https://github.com/OliverBokan) ([#16](https://github.com/devmesh-git/seerrtv/pull/16)), closing [#15](https://github.com/devmesh-git/seerrtv/issues/15).

## 0.34.0

### Added: Keyword filters show every pick, and keywords can be excluded

- **Request** – A user asked whether keywords could be stacked when filtering. They already could: each keyword picked in the Movies or Series filter drawer was added to the list, and the request sent them all (`keywords=12377,322268`), so results had to match every one. But the drawer only marked a keyword as selected while it was in the current search results. After searching for a second keyword, the first pick disappeared from view even though it was still applied, and the only way to remove it was to search for it again.

- **Change** –
  - Selected keywords now appear as chips above the search field and stay there across searches, under an "N selected" label. Up from the search bar moves onto the chips, Left and Right move between them, Enter removes one, and Down returns to the search bar.
  - New **Exclude Keywords** filter, below Keywords, for both Movies and Series. It sends `excludeKeywords=`, the same parameter as the Exclude Keywords filter in Seerr's web app. Its chips and check marks are red. A keyword can't be both required and excluded: picking it in one list removes it from the other.
  - Multi-select filters in the drawer's category list show how many values are picked instead of a dot. This covers Keywords, Exclude Keywords, Genres, Content Rating, Networks and Streaming Services.
  - `MediaFilters` still stores keyword IDs only, so `MediaDiscoveryViewModel` keeps a name for each keyword as it is picked. If filters come back with IDs it has no name for, it looks them up through Seerr's `keyword/{id}` endpoint.
  - New strings for Exclude Keywords, the "N selected" label and the search placeholder, in all ten app languages. The placeholder was hard-coded English before.

- **Verified** – On a Google TV emulator against a Seerr server, for Movies and Series: picking keywords across several searches keeps every chip. Removing a chip updates the results and clears its check mark. Reopening the Keywords screen still shows the chips, and Clear All Filters clears both lists. The requests carried both parameters (`keywords=193171,6282&excludeKeywords=297442`). The `keyword/{id}` name lookup only runs when filters are restored without names and was not exercised.

### Fixed: Pressing Up from filter search results opened the keyboard

- **Symptom** – In the Keywords, Studios and Original Language filters, pressing Up from the first result moved focus into the search field, and the on-screen keyboard opened. Getting anywhere else meant pressing Back to close it first.

- **Root cause** – The results list moved focus straight to the text field when going up, and on Android TV a focused text field opens the keyboard. Leaving the field with the D-pad also cleared focus without moving it anywhere, so focus could end up off the drawer.

- **Fix** – The search bar has its own focus target around the text field. Up from the results, and Down from the chips or the current selection, land on the bar without opening the keyboard. Only Enter on the bar starts typing. Leaving the text field with the D-pad returns focus to the bar.

- **Fixed alongside** – In Studios and Original Language, picking a value adds a "Current Selection" row above the search bar and shifts every row below it down by one. Focus stayed on the list but the highlight moved to the search bar, and Up from the results did nothing. The index now shifts with the row. Clearing the selection moves focus to the search bar instead of the row that just went away.

- **Verified** – On a Google TV emulator: in Keywords, Up from the results lands on the search bar with no keyboard, Up again reaches the chips, Down goes back through the bar to the results, and Enter on the bar opens the keyboard. In Studios: after picking Pixar the highlight stays on Pixar, Up reaches the bar and then Current Selection, and clearing it leaves focus on the bar. Original Language uses the same component but was not opened.

### Fixed: Release builds ran all of the app's debug-only logging

- **Symptom** – Release builds logged as much as debug builds did. In a debug build, 31 D-pad presses on the home screen produce about 1,470 log lines (142 KB) from the app, roughly 47 per press. Release builds did the same work on every key press: each message's string was built on the main thread, and one Back-press log captured a full stack trace. On a low-end TV box, that's main-thread time taken from scrolling.

- **Root cause** – Two separate mistakes, one in each direction:
  - `defaultConfig` in `tv/build.gradle.kts` declared its own `buildConfigField("Boolean", "DEBUG", "true")`, which replaced the `DEBUG` field AGP generates. Every build type, release included, got `DEBUG = true`, so all 396 `if (BuildConfig.DEBUG)` checks in the app passed in production.
  - `SeerrViewModel.kt` imported `BuildConfig` from the YouTube player library instead of the app's own, since a March 2026 change. The library's `DEBUG` is `false`, so that file's debug logging was off in every build, debug included.

- **Fix** –
  - The `DEBUG` override is removed. Release now gets AGP's `DEBUG = false` as a compile-time constant, so the guarded blocks are compiled out of release builds entirely. Debug builds are unchanged.
  - `SeerrViewModel` imports the app's `BuildConfig`, so its debug logs show in debug builds again.
  - Two blocks behind that wrong import also called `updateCategoryState(...)` before loading more of a home row. Those calls haven't run in any build since March. They are removed rather than revived, which keeps the behaviour every release since then has shipped with. They only re-emitted the row's existing counts, which made every home row recompose for nothing.

- **Verified** –
  - Both build types compile.
  - The generated `BuildConfig` has `DEBUG = false` in release and `true` in debug.
  - In the release APK's dex, strings from guarded logs (`At end of media`, `Scroll incomplete`, `navigateBack() called`, `Route:`) are gone. Unguarded ones like `Loading category:` remain.
  - Every `BuildConfig.DEBUG` block in the app was checked for code other than logging. Apart from the two `updateCategoryState` calls, they only build log messages, plus one empty `LaunchedEffect`.
  - The before figure of about 1,470 lines was measured on a debug build. A release build was not installed to measure after the fix, because that would need a signed-in release install on the emulator.

### Improved: The Recent Requests row fills in about 40% sooner

- **Symptom** – On the home screen, Recent Requests was one of the last rows to show posters. On a cold start, the row had data about 5.5 s after home started loading, while the discover rows were ready within about 1 s.

- **Root cause** – Seerr's `/request` list carries only TMDB IDs, so the row fetches `movie/{id}` or `tv/{id}` for every card to get its title and artwork. `fetchRecentRequests` wrapped each card's fetch in its own `coroutineScope { async { … } }`. `coroutineScope` waits for its children before returning, so the 20 fetches ran one after another, despite the `async`.

- **Fix** – One `coroutineScope` around the whole list, an `async` per card, and `awaitAll()`, which keeps the request order. A `Semaphore` caps it at 4 fetches at a time (`CARD_DETAILS_CONCURRENCY`). That stays under OkHttp's default of 5 requests per host, so the other home rows loading at the same time still get a connection.

- **Verified** – With `tools/perf` (a request-logging debug build) on a Google TV emulator against a Seerr server, alternating runs of the old and new builds, 4 each. Cold start: Recent Requests had data 3.29 s after home loading started, down from 5.55 s (−41%). Warm start: 3.25 s, down from 5.04 s (−36%). Same 73 API calls. The other rows were unaffected. Row order and the request action modal are unchanged. The test server has a single page of requests, so loading more was not exercised. The whole home screen still finishes at about the same time, because Recently Added fetches its cards' details one at a time as well. That row is next on the list.

### Improved: The splash screen is shorter and opens home with its rows already filled

- **Symptom** – Every launch spent about 6 s on the splash screen, mostly fixed pauses. Then home opened on placeholder cards that took several more seconds to fill.

- **Root cause** –
  - Each splash step paused after it was shown: 300 ms for an info step and 800 ms for a success step, on top of the work behind it. That was about 4.8 s per launch, plus a 300 ms and a 100 ms pause.
  - Home only started loading its rows after the splash had closed.

- **Fix** –
  - **Step pacing:** each step stays on screen for a minimum time before the next one appears (300 ms for info, 600 ms for success), and the work behind it counts towards that time. Steps stay readable and in order, but a slow step adds no extra wait. Warnings still hold the splash for 2 s and errors for 5 s.
  - **Home rows during the splash:** when the splash goes straight to home (no profile picker), the rows start loading as soon as Sonarr and Radarr have loaded, while the splash is still showing its results. `loadAllCategories()` no longer cancels a load that is still running unless a refresh was asked for. After "Ready!", the splash waits until the first home rows have data, for at most 3 s, so home opens filled.
  - **No duplicate step:** a step identical to the one just shown is not repeated. The validation effect can restart once during startup.
  - **Removed pauses:** the two other fixed pauses are gone.
  - Sonarr and Radarr load concurrently, each with its servers in parallel, and the API client allows 8 requests per host instead of OkHttp's default 5.

- **Verified** – On a Google TV emulator, cold start, from launch:
  - The steps appeared one at a time, in order: Configuration, Connection, Authenticating, Loading Sonarr, Sonarr (green), Loading Radarr, Radarr (green), Plex detected (green), Ready!
  - Every home row had data by 3.6 s, before "Ready!" at 4.2 s.
  - Home opened at about 4.9 s with its rows filled.
  - An earlier version that started the rows at the same time as Sonarr made Sonarr wait behind them (up to 2.6 s); starting them right after fixed that.
  - Warning and error holds and the profile-picker path are unchanged and were not exercised.

### Improved: The details screen polls less for titles with nothing in progress

- **Symptom** – With a title's details open, the app polled Seerr every 30 s even when the title was fully available or had never been requested. Each poll makes Seerr fetch the title from TMDB. Each poll also cleared and refetched the Similar Titles row while a download was progressing.

- **Fix** –
  - Titles whose normal and 4K statuses both have nothing in progress (not requested, available, blocklisted or deleted) and that have no active download are polled every 2 minutes. Pending, processing and partially available titles stay at 30 s, and downloads at 15 s. A request made from the screen still refreshes it immediately.
  - The Similar Titles fetch is keyed on the title's id and type instead of the whole details object.

- **Verified** – Both build types compile. Polling intervals were not timed on the emulator.

### Improved: Recently Added and Recent Requests fill in about 3.5× sooner, with 45% fewer API calls

- **Symptom** – After every launch, the home screen made 72 API calls and downloaded about 2 MB of JSON before every row was filled. Recently Added and Recent Requests were the last rows, about 6 s after the others started loading.

- **Root cause** – Both rows fetch `movie/{id}` or `tv/{id}` for every card, 34 calls on the test server, because Seerr's lists carry only TMDB IDs. Each of those calls is a TMDB fetch on the server. Running them in parallel didn't shorten the total, because each call got slower as more ran at once. Recently Added also ran its fetches one at a time.

- **Fix** –
  - Recently Added fetches its cards in parallel, like Recent Requests (above).
  - Both rows share one in-flight fetch per title and one concurrency limit of 4.
  - New `CardMetadataStore` keeps each card's title, artwork and overview for 24 hours, keyed by type, id and language. It is held in memory and in a JSON file in the cache directory. The file is read once and written after each row load, off the main thread, and is cleared when the server connection changes.
  - Request and availability status still come from the live list on every load.

- **Verified** – With `tools/perf` on a Google TV emulator, alternating 4 runs each against the build without the store. From the second launch onwards:
  - API calls: 72 → **39**.
  - JSON downloaded: 2,025 KB → **326 KB**.
  - Per-card details calls: 34 → **1**.
  - Both rows filled about **1.7 s** after home started loading, down from 6.1 s on a cold start; 1.7 s down from 5.5 s on a warm start.
  - The first launch is unchanged: 72 calls, which then fill the file (about 15 KB).
  - One duplicate per launch (a title in both rows) is gone.

### Fixed: Home rows fetched their first page twice, and refreshing Upcoming skipped ahead

- **Symptom** – Every launch fetched `/media` (Recently Added) and `/request` (Recent Requests) twice, and the real fetch waited for the throwaway one. After a request, refreshing the row repeated the pattern. Separately, refreshing an Upcoming row loaded its *next* page instead of the first, and rewound the matching Popular row.

- **Root cause** – Pagination was "reset" by calling the list endpoint with `reset = true` and throwing the result away. `loadCategory` did that before its forced loads, as did `resetApiPagination` and `clearCategoryData`. Each caller then reloaded the row with `forceRefresh`, which passes `reset = true` and fetches page 1 itself. The Upcoming rows reset `discover/movies` / `discover/tv` but paginate under their full query (`…?primaryReleaseDateGte=<today>`), so their own cursor never reset and Popular's did.

- **Fix** – These resets now only reset the pagination state, through `SeerrApiService.resetPaginationState`, with no network call. The Upcoming rows reset the key they actually paginate under (`upcomingMoviesEndpoint()` / `upcomingSeriesEndpoint()`).

- **Verified** – With `tools/perf` on a Google TV emulator, alternating 3 runs each:
  - API calls per launch: 39 → **37**.
  - JSON: 326 → **269 KB**.
  - Duplicate calls: 5 → **3**. The remaining ones are `/settings/public` and the watchlist membership check.
  - Recently Added had data 0.62 s after home loading started (was 1.7 s); Recent Requests 0.57 s (was 1.4 s).
  - No API errors, and both Upcoming rows loaded.
  - The refresh after a request was not exercised: it needs a real request on the server.

### Improved: Startup reads the server's public settings once instead of three times

- **Symptom** – Every launch fetched `/settings/public` three times within a few seconds.

- **Root cause** – Media-server detection and the content-visibility refresh (hide available / blocklisted) each fetched it after sign-in. `MainActivity` then ran media-server detection a second time.

- **Fix** – `SeerrApiService.getPublicSettings()` shares one response for 30 s behind a mutex, and drops it whenever the server configuration changes. Both readers use it.

- **Verified** – With `tools/perf`, alternating 2 runs each: API calls per launch 37 → **35**, duplicate calls 3 → **1**. The one left is the watchlist membership check. No API errors.

### Fixed: Making a request made every poster and backdrop download again

- **Symptom** – After a request was sent, the home screen reloaded the artwork for every row, including posters that hadn't changed. On a slow connection or a low-end box, the rows refilled slowly and the D-pad felt sluggish for a while afterwards.

- **Root cause** – The request success path (`RefreshManager.handleRequestSuccess`) and the home screen's refresh after a request (`MainScreen`) both cleared Coil's whole memory **and** disk cache. Nothing about the artwork changes when a request is made: the request and availability badges on the cards are drawn by the app, not images. The clear dates back to before the open-source release, and nothing records why it was added.

- **Fix** – Both clears are removed, along with the now-unused `SeerrTV.clearImageCachesAsync()`.

- **Verified** – Both build types compile. No other code clears the image cache. This was not measured end to end: submitting a request on the test server can start real Sonarr/Radarr downloads.

### Improved: Opening a title's details makes fewer, smaller requests

- **Symptom** – Opening a movie made 4 API calls: details, ratings twice, and similar titles. On a slow device, the polling loop's first cycle then fetched details and ratings again, for 6 calls. The backdrop was TMDB's `original` image, often 4K and several megabytes, even though the TV shows it at 1080p behind a dark gradient. The person screen did the same for every backdrop it cycled through or focused.

- **Root cause** –
  - `fetchMovieDetails` fetched ratings itself. `fetchMediaDetails` then fetched them again through `getRatingsCached`, which missed because only `getRatingsCached` fills its cache. The ratings call goes through Seerr's slow RT/IMDb proxy and only started after the details had arrived.
  - The polling loop's first cycle always fetched, even when the screen had fetched the same title a moment earlier. Its 1 s cooldown only covers the case where both happen together.
  - The details and person backdrops requested `/t/p/original/`.

- **Fix** –
  - `fetchMovieDetails` returns details only, like `fetchTVDetails`, and drops its cache writes. Those stored minutes in a milliseconds field, so every entry was already expired when written.
  - Ratings come only from `getRatingsCached`. They are fetched alongside the details instead of after them, and polling still reads them from the cache without fetching.
  - The polling loop's first cycle reuses the screen's result when it is under 10 s old.
  - Details and person backdrops use `w1280`, the size the home backdrop already uses. The details backdrop also shares the home backdrop's cache keys, so a title opened from home reuses the image already loaded there.

- **Verified** – With `tools/perf` on a Google TV emulator, opening the first Recently Added movie:
  - API calls: 4 → **3**, with no duplicate. On the slowed emulator, the build without the polling fix made 6 calls.
  - Image downloads: 720 KB → **486 KB**, with no `original`-size image.
  - TV details and the person screen were not part of the scripted run.

### Improved: D-pad movement on the home rows does less work per press

- **Symptom** – Every left/right press on a home row did more work than it needed to, which shows up as stutter on low-end TV boxes:
  - It rebuilt both the card losing focus and the card gaining it, and the focus-zoom animation never actually played.
  - It recomposed the whole card on every frame of the zoom.
  - It started a new full-screen backdrop download and crossfade, even while the key was held.
  - It drew the backdrop's gradient twice during the crossfade.

- **Root cause** –
  - The row's `LazyRow` keyed each card on its index *and whether it was selected*. A selection change therefore changed two keys, so Compose disposed those cards and built new ones. A freshly built `animateFloatAsState` starts at its target value, so there was nothing to animate.
  - The zoom value was read during composition through `Modifier.scale`.
  - `ApiResult.Loading` was a plain class, so each `ApiResult.Loading()` built during composition compared unequal to the last. Effects keyed on it restarted, including the carousel's load-more check.
  - `visibleCategories` was rebuilt on every recomposition of the home screen, so the rows section could never skip.

- **Fix** –
  - Each card's key is its media type and id, deduplicated, and stays the same while the card stays in the row. `contentType` is set as well. The unused forced-recomposition keys are gone.
  - The focus zoom on media cards, category cards and app tiles is applied in `graphicsLayer`, so the animation only redraws.
  - `ApiResult.Loading` is a `data object`.
  - `visibleCategories` is remembered.
  - The home backdrop changes only after focus has rested on a card for 250 ms. The first backdrop still shows immediately.
  - The gradient is drawn once, over the crossfade.

- **Verified** – On a Google TV emulator:
  - The home rows render with the backdrop and a single gradient.
  - The focused card zooms with its border, and the backdrop follows focus once it rests.
  - With 15 RIGHT presses sent back-to-back, as when a key is held, backdrop downloads went from 10–11 to **1**, and image traffic from 2.5 MB to **0.7 MB**.
  - The slower scripted run, about 350 ms per press, still loads every backdrop, as intended.
  - Frame timings from this session can't be compared: the emulator slowed to about 3 s per cold start for every build, old and new alike.

### Improved: Less repeated work on the main thread

- **Fix** –
  - **Profiles:** the decoded profiles list is kept for as long as the stored JSON is unchanged. Every localized API call reads the active profile's language, often on the main thread, and each read used to decode the whole profiles JSON (40+ times per home load).
  - **Custom sliders:** their saved title and type are only written when they changed. Every home load wrote them with a synchronous `commit()` on the main thread.
  - **Image auth:** the Seerr origin used by the image auth interceptor is computed once per server configuration. Before, it was rebuilt with a fresh regex for every image request, TMDB ones included.

- **Verified** – Both build types compile. A regression run of `tools/perf` loaded every home row and image, with no API errors.

### Improved: Rows and grids redraw less, and the highlight keeps up with the D-pad

- **Symptom** – A change to any home row, such as a page loading, a placeholder or a reset, recomposed every row on the screen. Each recomposition also rebuilt a string key from every item in the row. On the home rows and in the Discovery grid, the highlight landed one frame after each D-pad press.

- **Root cause** –
  - Each `EnhancedMediaCarousel` collected four ViewModel flows (`categoryStates`, `showPlaceholders`, `carouselResetEvents`, `carouselUpdates`) that hold state or events for *all* rows.
  - The selected index was copied into each row's state, and into the grid's, inside a `LaunchedEffect`, which runs after the frame.
  - Several lists had no item keys: cast and crew, Similar, Person screen credits, custom slider rows and the Discovery grid.

- **Fix** –
  - Each carousel reads those flows only through `derivedStateOf` slices for its own category, so other rows' changes no longer recompose it. The item content key is remembered per list.
  - The home rows copy the selected index during composition, only when the category, index or row list changes, as the effect did. The Discovery grid compares cells against the selected row and column directly.
  - A shared `uniqueLazyKeys` helper gives those lists stable keys from item ids, with a suffix on repeats, since duplicate keys crash a lazy list. The home carousel uses it too. The home rows column also sets `contentType`.

- **Verified** – On a Google TV emulator:
  - Home: right along a row, down to the next row and right again. The highlight moved each time, and no stale highlight was left on the row above.
  - Details: Crew and Similar Movies rows.
  - Person screen: Known For, three presses right.
  - Discovery grid (Action): down, right, up. The highlight followed, and the grid kept the focused row at the top.
  - No crashes. A `tools/perf` regression run loaded all rows with 35 API calls and no errors.
  - Frame timings could not be compared because the host was overloaded.

### Improved: Smaller fixes from the performance review

- **Clock** – the top-bar clock kept a time value that changed every second, so it recomposed every second and re-read the 24-hour preference each time. It now keeps minute precision and wakes at the start of each minute.
- **Home carousel** –
  - It wrote to `ScrollPositionManager` during composition. That write now happens in a `SideEffect`, after the composition is applied.
  - A `rowState` object and a `highestSuccessfulPosition` state were written on every press and scroll but never read. Both are removed.
- **Media cards** –
  - The image request for each poster and person photo is remembered per image path.
  - The card gradients are shared constants instead of new brushes on every recomposition.
  - The status icon's 80% alpha uses `CompositingStrategy.ModulateAlpha`, so it no longer renders through an offscreen layer on every card.
- **Re-sign-in** – when a session expired, each request in flight ran its own login (a dozen at once while home rows load). Requests now share a single sign-in behind a mutex. A counter of completed sign-ins tells a request whether another one already signed in after it was sent, and if so it reuses that session. (Comparing the token itself didn't work: any response that sets a session or CSRF cookie, including the 401, replaces it, so the sign-in could be skipped and the request fail again.)
- **Connect timeout** – down from 30 s to 10 s, so an unreachable server no longer holds each splash step for 30 s. Read and request timeouts are unchanged.
- **Unused dependency** – `androidx.tv:tv-foundation` is removed; nothing imported it.
- **Discovery images** – two keyword-header images in Discovery now use the app's image loader. Without it, Coil built a second default loader with its own caches.
- **Studio and network logos** – the six details on each page of the Studios and Networks rows load in parallel instead of one after another. Their caches are now thread-safe maps.
- **Custom sliders** – a custom slider row's first load no longer forces a second fetch while `loadDiscoverSliders` is already loading it.
- **Tooling** – Compose compiler reports can be generated with `-PcomposeReports=true` (see `tv/build.gradle.kts`). They show every app composable is skippable with strong skipping, and only 157 of about 13,800 arguments unstable, so no stability configuration was added.
- **Verified** –
  - Both build types build, including the R8 release build.
  - On a Google TV emulator, the clock rolled over to the next minute within 2 s.
  - Cards render with their status badges and backgrounds.
  - A `tools/perf` run loaded all rows and 14 images with 35 API calls and no errors.
  - The session-expiry path and the 10 s timeout were not exercised.

### Improved: A D-pad press no longer recomposes the whole app

- **Symptom** – Every D-pad move anywhere in the app recomposed the app's root (`setContent` in `MainActivity`) and the top-bar controller. It also rebuilt and re-registered the home, top-bar and details screens' D-pad configurations.

- **Root cause** –
  - Each D-pad move replaces `AppFocusManager.currentFocus`. The root read it directly to build the top-bar flags, and `TopBarController` keyed an effect on it, so both recomposed on every press.
  - Screens build their `ScreenDpadConfig` inline, with fresh lambdas and transition maps, so `LaunchedEffect(config)` saw a new config on every recomposition and registered the screen again.

- **Fix** –
  - The root and `TopBarController` read only which top-bar element is focused, through `derivedStateOf`, so they recompose only when that changes.
  - New `rememberStableDpadConfig()` returns one config object per screen whose callbacks forward to the latest handlers. Home, the top bar and the details screen use it.
  - `MainScreen` still recomposes on each press, because the title and overview at the top follow the selection.

- **Verified** – On a Google TV emulator:
  - along and down the home rows;
  - Up into the top bar (Search highlighted with its label and the refresh hint);
  - Left to Movies, then Down back to the rows, landing on the same card as the previous build;
  - on the search screen, Up lands on Settings (Search is hidden there), as before.

### Fixed: Holding a direction on a home row could make it jump back

- **Symptom** – Holding Left or Right on a home row, or pressing quickly, could make the row stutter or snap back to an earlier position while it was still scrolling to the newest card.

- **Root cause** – Every press started a new scroll job for the carousel, wrapped in `NonCancellable`. When a newer press began its animation, the older job's animation was cancelled. But `safeScrollToItem` caught that cancellation as an ordinary error and carried on: 50 ms later the old job ran its "off-screen" safety check and could jump the row instantly, fighting the newer animation.

- **Fix** – The carousel keeps the latest selection's scroll job and cancels it when the next selection arrives. `NonCancellable` is removed from the selection scroll and from `safeScrollToItem`, which now rethrows cancellation. The scroll positions and rules themselves are unchanged.

- **Verified** – On a Google TV emulator, 15 Right presses sent back-to-back moved the selection to the 16th card in the usual slot. A second screenshot 2 s later showed it in the same place, with no jump back. Moving Left one card scrolled the row by one with the selection in the same slot.

### Improved: The filters drawer opens without reloading its lists

- **Symptom** – Every time the Movies or Series filters drawer opened, it fetched the regions, languages, genres and streaming providers again, one after another, and the Streaming Services screen fetched the providers a second time. Provider logos were downloaded at TMDB's `w500` size for a 60 dp tile.

- **Fix** –
  - `MediaDiscoveryViewModel` keeps these lists for the session. Regions and languages are fetched once, in parallel. Genres are cached per media type and language, and providers per media type and region.
  - Reopening the drawer still starts the language search from the full list.
  - Provider logos use `w154`, the smallest TMDB size that covers 60 dp at 1080p.

- **Verified** – On a Google TV emulator, in Movies:
  - The first drawer open made 4 requests (regions, languages, genres, providers); the second made none.
  - The Genres screen listed every genre from the cache.
  - Streaming Services made no API call and showed its 20 logos at `w154`.

### Improved: Coming back from making a request no longer freezes the D-pad for 3.5 s

- **Symptom** – After making a request, returning to the home screen blocked all D-pad input for about 3.5 s while Recent Requests refreshed. Several code paths each started their own forced refresh of that row.

- **Root cause** –
  - Home's refresh on return waited a fixed 2 s "for the server", then started the refresh, then waited a fixed 1.5 s for it, with key events ignored throughout. Seerr saves a request before it answers, and the request handler had already refreshed the row when the request succeeded.
  - `refreshCategoryWithForce` only launched the load, then guessed with a fixed 500 ms delay before checking whether the row was empty.
  - The request handler, the request view model and home on return each started a separate forced refresh.

- **Fix** –
  - `refreshCategoryWithForce` waits for the load itself and returns its job.
  - If a forced refresh of the category is already running, at most one more run is queued after it.
  - Home blocks keys only until that job finishes, with no fixed waits, and for at most 3.5 s (the old fixed wait) so a slow or unreachable server can't leave the remote dead. A refresh that runs longer still fills in the row when it lands. It then moves the selection to the newest request, as before.

- **Verified** – On a Google TV emulator against a Seerr server, with a request for an unreleased title (Spider-Man: Beyond the Spider-Verse, June 2027), removed again afterwards:
  - **Request:** the POST took 0.5 s. Recent Requests was refreshed with the new title first after 1.55 s, from one `/request` call plus that title's details, and one queued rerun followed.
  - **Return to home from details:** the refresh finished in 0.46 s with one `/request` call. Two D-pad presses sent 0.5 s and 0.75 s after Back both moved the selection; before, input was ignored for about 3.5 s.
  - **Remove from Radarr** (`DELETE /media/{id}` and `/media/{id}/file`): the row was correct again after 2.75 s, from three `/request` calls and no card-details calls.
  - The original flow, per the review, made about 7 `/request` calls and 40–60 card-details calls after a request.

### Improved: The baseline profile now covers the screens people actually use

- **Symptom** – The baseline profile shipped since 0.31.0 was recorded on a device whose home screen never got past its loading placeholders. It contained `MediaCardPlaceholder`, but no media card, carousel, details, browse or Discovery code. So the code behind the first home scroll and the first screens opened ran interpreted on every install. Its startup profile was also a byte-for-byte copy of the full profile, which defeats the dex layout it is meant to drive.

- **Fix** – The generator (`baselineprofile/…/StartupBaselineProfileGenerator.kt`) now has two tests. Both wait for real media posters on screen rather than for "idle".
  - **`startup`** records launch up to the first posters, and is the only input to the startup profile.
  - **`journeys`** records three journeys, each from a fresh launch: scrolling the home rows; opening a title's details and scrolling to cast and similar titles; and browsing Movies.
  - D-pad input only, so nothing is changed on the server. It was regenerated on the Google TV emulator, signed in to a Seerr server.

- **Verified** – The new profile has 33,472 rules (was 24,200), including:
  - 102 for `MediaCardKt`, 142 for `EnhancedMediaCarouselKt` and 84 for `CarouselComponentsKt`;
  - 224 for `MediaDetailsKt`, 199 for `MediaBrowseScreenKt` and 47 for `DiscoveryGridKt`.

  The previous profile had none of these. The startup profile is now separate (28,079 rules). The run was pinned to the emulator with `ANDROID_SERIAL`; the attached phone was untouched. Profiles take effect only in release builds, so the debug-build measurements in `tools/perf` do not show this change. A release comparison (`tools/perf/release_compare.py`: `benchmarkRelease` with `speed-profile`, the build before this release's performance work against 0.34.0, 3 alternating rounds) measured home showing media cards 13.1 s → 6.7 s after launch, and D-pad scroll p90 / p99 frames 21 / 27 ms → 19 / 23 ms. That covers all of 0.34.0's changes together, not the profile on its own.

### Improved: Large debug dumps no longer run in release builds

- **Symptom** – Every details open and every polling cycle converted whole objects to text for logging: full TV details (cast, crew, seasons), media details and ratings results. Release builds did this on the main thread.

- **Fix** – These five logs in `SeerrViewModel` and `SeerrApiService` are behind `BuildConfig.DEBUG`. Since the `DEBUG` fix above, release builds compile them out.

- **Verified** – Both build types compile.

### Fixed: A cancelled request could show up as "Error loading media"

- **Symptom** – Settings > Diagnostics listed "Job was cancelled" entries (shown as `nn1: Job was cancelled` in release builds) alongside real server errors. Reported against 0.32.0 on a German-language TV, where eight of them appeared in the same minute as a burst of 500s from the user's server. The 500s were the server's own failed TMDB fetches (`"Unable to retrieve popular series."`). The cancellations came from the app.

- **Root cause** – When the coroutine running a request is cancelled (for example, the home load it belongs to is replaced or its screen goes away), the in-flight request throws a `CancellationException`. `SeerrApiService` caught it with its generic `catch (e: Exception)`, recorded it in Diagnostics and returned an `ApiResult.Error`. The code after the call keeps running until it next suspends, so `SeerrViewModel` wrote that error into the row, which showed "Error loading media". The same applied to category cards, media details, Similar titles and the details polling failure count. A cancelled Radarr or Sonarr configuration load also replaced the saved servers with an empty error entry. That list is what the request dialog reads after the app is restored from process death.

- **Fix** – `SeerrApiService.handleApiException` rethrows when the calling coroutine has been cancelled, before logging or recording anything. The check is on the coroutine's own state rather than the exception type, because Ktor also throws a `CancellationException` when `refreshHttpClient` closes the client mid-request, and that one is a real failure. The Radarr and Sonarr configuration loads rethrow on cancellation and leave their cache as it was. The nine `SeerrViewModel` handlers that turn an exception into UI state (home rows, category cards, media details, recently added, recent requests, similar titles, details polling) make the same check first. All loading flags on these paths are reset in `finally` blocks, so a cancellation that now propagates can't leave one stuck.

- **Verified** – Compiled and unit tests pass. On a Google TV emulator the home screen, opening and leaving details pages, and search while typing all behave as before, with no errors logged. A cancellation mid-request could not be reproduced there: the test server answers in about 20ms and the emulator's network-delay setting didn't slow that traffic, so the before/after difference is established by the code path, not observed.

### Added: Top bar icons show their name when highlighted

- **Request** – A user kept forgetting which top bar icon was Movies and which was Series, and asked for hover text. TV remotes have no hover, so the name now appears for whichever icon has focus.

- **Change** – When a top bar icon is highlighted, a small pill with its name fades in just below it. This covers Settings, Series, Movies, Search and the profile avatar ("Profiles", a new string translated into all ten app languages). The pill is drawn outside the icon's bounds, so showing it never moves the other icons. The avatar's pill is right-aligned so it stays on screen. The Movies and Series icons' screen-reader descriptions were hard-coded English and now use the app's translated names, the same ones as the pills.

- **Fixed alongside** – The "Press UP to refresh all categories" hint was centered across the whole screen. In German it ran underneath the Settings icon. It is now centered in the space to the left of the icons.

- **Verified** – On a Google TV emulator in English and German: each pill appears for the focused icon and clears when focus moves down into the rows. On the Series browse screen the Series icon is hidden and the remaining pills still line up. The German refresh hint no longer overlaps the icons.

### Fixed: Tags picked in the request dialog were sent as text

- **Symptom** – None reported. Found while comparing SeerrTV's request payload with Seerr's web app, after a community question about Prowlarr search categories. The categories turned out to come from Lidarr and Sonarr and have nothing to do with SeerrTV.

- **Root cause** – The request dialog sent the tag IDs you picked as strings (`"tags": ["3"]`). Seerr's web app sends numbers, and Seerr compares them with the numeric default tags configured for the Sonarr or Radarr server. A string never matches a number, so Seerr always treated them as an override, even when they were the same tags. Sonarr and Radarr then received the IDs as strings mixed with the numeric ID of the per-user tag Seerr adds.

- **Fix** – `MediaRequestBody.tags` is now a nullable `List<Int>`, and the dialog passes the IDs as numbers. When no tags are picked the field is left out, as the web app does, so Seerr applies the server's default tags and any override rules.

- **Verified** – Compiled, and unit tests pass, including a new `MediaRequestBodyTest` that checks the encoded JSON: no `tags` key when none are picked, and numeric IDs when they are. Checked against Seerr's `MediaRequest.ts` and `MediaRequestSubscriber.ts` on `develop`. Not exercised against a live server, because that would add a title to the test server's Sonarr or Radarr and start a search.

### Changed: README

- The README now names [Seerr](https://github.com/seerr-team/seerr) as the primary backend, with Jellyseerr and Overseerr as legacy servers, and lists features added since it was last updated: server-driven home rows, Similar titles, blocklist and "Hide Available Items" support, watchlist, and root folder selection for movie requests.
- A new FAQ entry explains that turning on gzip or Brotli compression in a reverse proxy in front of Seerr speeds SeerrTV up over slow or remote connections.
- The signing setup in the README and `docs/SIGNING_SETUP.md` uses a generic example keystore path.

### Changed: Dependency updates

- Removed `androidx.tv:tv-foundation` 1.0.0. Nothing in the app used it.

No other dependency versions changed.

## 0.32.0

### Fixed: Search results could not be reached or opened with the D-pad

- **Symptom** – After typing a search and confirming it, D-pad Down did nothing and focus stayed on the search bar. If the first result did get highlighted, Enter reopened the keyboard instead of opening the title. The top bar was also missing from the search screen. Discover and genre rows were unaffected. Reported on a BenQ Android TV projector against 0.31.0, but present on every device since 0.30.0.

- **Root cause** – 0.30.0 added external deep links and changed the search destination's route from `search` to `search?query={query}`. Every place that derives a screen name from the route took everything before the first `/`, and a query-only route has no `/`, so the search screen came out as `search?query={query}`. `MediaDiscoveryScreen` registers its D-pad handlers with `DpadController` under `search`, so no registered screen matched and every key on the search screen went unhandled. The same name kept `MainActivity` from showing the top bar and never matched the search checks in `TopBarController`. Mixed routes such as `mediaDiscovery/...?image=` still split cleanly, which is why the other grids kept working.

  The highlight people did see came from the search field's own key handler, which draws the first result as selected without going through the controller. Enter does go through the controller, and with no screen registered, nothing handled it.

  Reproduced on a Google TV emulator: every key on the search screen logged `MainActivity key event result: false`.

- **Fix** –
  - New `baseRoute()` returns a route's first path segment with the query string removed. `NavigationCoordinator`, `MainActivity` and `TopBarController` all use it, so `search?query={query}` resolves to `search` again. Covered by `BaseRouteTest`.
  - Pressing Down in the search field now reaches the results in one press. Moving to the results used to set only the screen's own highlight, leaving the app-wide focus state on Search. Clearing the text field's focus then fired `onFocusLost`, which put the selection back on the search bar. Moving to the results now goes through the same path as grid navigation, and losing field focus no longer pulls the selection back once the grid is selected. Confirming a search (Done on the keyboard) also moves to the results before clearing focus. The Movies and Series browse screens use the same search bar, so they got the same two changes; without them, confirming a search there would have left focus on the search bar.

- **Verified on a Google TV emulator** against a Seerr server: confirming a search moves to the first result. Down and Right move through the grid, Enter opens the title, and Back followed by Up returns to the search bar. From the search field with the keyboard closed, a single Down reaches the first result. The same flow was checked on the Movies and Series search bars: confirming lands on the first result, and Enter and Back work from there.

### Fixed: A search deep link opened with nothing highlighted

- **Symptom** – Opening `seerrtv://search?query=…` while SeerrTV wasn't running showed the results with no highlight on the search bar or the grid, until the first D-pad press.

- **Root cause** – Two things. The search screen only set its starting focus when opened without a query. That check predates deep links, when search never received one. Fixing that alone wasn't enough: on a cold start the deep link passes through the main screen on its way to search, the main screen stays drawn during the exit transition, and its rows finished loading in that window. Its initial-focus effect then moved focus back to the first row, about 100ms after search had set it.

- **Fix** – The search screen starts on the search bar whether or not it was opened with a query, unless it's returning from a title. The main screen's initial-focus effect now runs only while main is the current destination.

### Fixed: Opening search showed the previous search's results

- **Symptom** – After a search deep link, opening search from the top bar showed an empty search box above the deep link's results.

- **Root cause** – Every results screen shares one discovery ViewModel. Opening search with an empty box didn't clear it, so whatever the last search loaded stayed on screen.

- **Fix** – Search now loads for the query in its box: an empty box clears the results, and any other query that isn't already loaded is fetched. The box keeps what the user typed when they come back from a title. A new query from a warm deep link replaces the box's text because it differs from the last one applied, so a query the user edited isn't overwritten when they return from a title.

- **Verified on a Google TV emulator**, together with the deep-link behaviour from 0.30.0 and 0.31.0: search and details links, cold and warm, a second link with a new query, Back returning to the calling app with SeerrTV kept running, and reopening SeerrTV from the launcher after a deep link. A normal launch still highlights the first row.

### Fixed: Returning from a title replaced a Series search with the default list

- **Symptom** – Search in Movies and open a title. Then open Series, search, open a title and press Back. Series showed its default popular list under the search text instead of the search results. It also happened with Series first and Movies second. Present in 0.31.0.

- **Root cause** – Movies and Series share one ViewModel with a single set of filters. Opening Series after Movies first switched the filters to TV, but in the same frame the "load the browse grid" effect read its filters from collected state that hadn't caught up yet, so it still held Movies' filters. It browsed with them, which put Movie filters back into the ViewModel on the Series screen. Nothing looked wrong at that point. The next time Series came back from a title, it found filters for the wrong media type, re-initialized, and ran the default browse, which overwrote the search results.

- **Fix** – The effect reads the filters and sort from the ViewModel itself and only uses filters whose media type matches the screen, falling back to that screen's defaults.

- **Verified on a Google TV emulator** in both orders, Movies then Series and Series then Movies. The search results and selection come back after a title, and clearing the search box still restores the default list.

### Changed: Dependency updates

- Android Gradle Plugin 9.4.0 → 9.4.1
- Coil 3.6.2 → 3.6.3
- Ktor 3.5.2 → 3.6.0
- Gradle Versions Plugin 0.62.0 → 0.64.0

The Compose BOM stays on 2026.09.00, the latest stable. Navigation Compose stays on 2.9.8: 2.10.1 still requires `minSdk` 24 (checked in its AAR manifest), and this app supports API 23. See 0.31.0 for the full reasoning.

## 0.31.0

### Added: A baseline profile covering SeerrTV's own startup

- **What changed** – Release builds now carry a baseline profile recorded from SeerrTV's own cold start, so the classes and methods the app touches while launching are compiled ahead of time instead of being interpreted and JIT-compiled on the device.

- **Why** – Play vitals recorded an ANR on 0.29.0 whose main thread was *runnable* rather than blocked, sitting in `WindowInsetsRulers.<clinit>` — reached from `AndroidComposeView.<init>` during the first `setContent` — with a concurrent GC running alongside it and the profile saver still active. That is the signature of a cold start grinding through class loading and verification on a device where nothing had been compiled ahead of time yet.

- **What was already there** – The APK has always contained `assets/dexopt/baseline.prof`, merged from the profiles that AndroidX and Compose ship inside their own AARs. What was missing was a profile covering SeerrTV's own code — `MainActivity`, the navigation graph, the Hilt-generated graph, the app's composables. That is what this adds.

- **Where it helps, and where it does not** – On API 31 and above the platform uses the embedded profile at install time, so the first launch benefits. On API 28–30 the profile is written during the first run and compiled in the background afterwards, so there it improves the second and later launches rather than the first. Below API 28 it does nothing. The other two ANRs seen on 0.29.0 are untouched by this and were never app-side: one was the main thread waiting on `system_server` for a permission check during `DecorView` construction, the other the RenderThread wedged inside a vendor Mali driver while the window was being stopped.

- **Generating it** – `./gradlew :tv:generateBaselineProfile`, against a booted TV emulator or a connected Android TV device. Gradle Managed Devices cannot be used here: they reject TV system images outright, and a phone image is not a substitute because SeerrTV requires `android.software.leanback` and will not install on one. With more than one device attached, pin the right one with `ANDROID_SERIAL` or the test will also run on any connected phone.

- **Not automatic** – Generation is a deliberate manual step, so cutting a release never requires a booted emulator. The result is committed under `tv/src/main/generated/baselineProfiles/`; regenerate it when the startup path changes meaningfully.

- **The generator drives the D-pad** rather than looking up Compose nodes, because which screen startup lands on depends on what is stored on the device — an unconfigured device shows the configuration flow, a configured one the browse rows, a multi-profile one the profile picker. D-pad input is meaningful on all of them, so focus traversal and row rendering are recorded either way and the generator cannot fail hunting for a node that is not on screen. Only DOWN and RIGHT are sent: pressing centre would open a detail screen or a request modal depending on where focus happened to be, which would make the recorded profile depend on the device's library contents.

- **Size cost** – The release APK grows from 13.83 MB to 14.41 MB, about 560 KB, and the AAB by roughly the same. Only 12 KB of that is the bigger profile (`assets/dexopt/baseline.prof`, 15.7 KB → 28.0 KB). The rest is the startup profile doing its job: AGP redistributes classes across the dex files so the startup path clusters together — `classes.dex` loses 2.2 MB while `classes3`/`classes4` gain it back — and that ordering compresses less well than the original. Setting `includeInStartupProfile = false` in the generator would recover most of the size at the cost of the dex-layout benefit.

- **Build impact** – `assembleDirectRelease` and `bundlePlayAppRelease` are unchanged as commands, produce the same set of entries and an identical merged manifest, and are still signed with the release key; `profileinstaller` was already present transitively through Compose. The plugin does add two build types, `nonMinifiedRelease` and `benchmarkRelease`, which exist only to be installed on a throwaway device while generating. They are declared explicitly in `tv/build.gradle.kts` so they can be signed with the debug key — left to itself the plugin creates them with `initWith(release)`, which would make generating a profile impossible without the release keystore.

### Added: API contract tests against committed fixtures

- **What changed** – A new `ApiContractTest` decodes committed JSON fixtures for the response types the app actually parses: `Discover` (the busiest decode path, nine call sites), `SearchResponse`, `RequestResponse`, Radarr servers, and public settings. It lives in a new `src/sharedTest` source set compiled into both `src/test` and `src/androidTest`, so the same assertions can run on the JVM and on a device.

- **Why these types** – They cover the paths hardest to reach by hand. Driving the request UI writes to a real Seerr instance, so the request list had never been exercised; a fixture covers the decode half with no side effects. Search is the only structurally unusual case — `SearchResult` is a sealed interface — and the test pins that each entry lands as the right concrete type.

- **Tests now use the app's real codec** – `seerrApiJson` was extracted from a private property of `SeerrApiService` to an `internal` top-level value. The existing serialization tests each re-declared their own `Json { … }` with a comment saying it mirrored the service's; a mirrored copy keeps passing the moment a flag like `coerceInputValues` changes on one side only. `PublicSettingsResponse` became `internal` for the same reason — `hideAvailable` and `hideBlocklisted` are applied client-side, so a decode regression there would surface titles that should be hidden.

- **Fixtures** – `settings_public.json` and `status.json` were captured from a live instance and scrubbed of hostnames, URLs and identifiers (`applicationUrl`, `jellyfinExternalHost`, `plexClientIdentifier`, `vapidPublic`, `applicationTitle`), then checked programmatically for leftovers. Everything else is synthetic and uses `example.invalid`.

- **Incidental fix** – `androidTestImplementation(libs.androidx.ui.test.junit4)` had never resolved: it takes its version from the Compose BOM, and the BOM was only applied to the `implementation` configuration. Nothing noticed because the module had no `androidTest` source set to build. The BOM is now applied there too.

- **What these tests do not cover** – They run on unminified classes, so they cannot tell you whether R8 stripped a serializer. Making them run inside the minified APK was attempted and abandoned; see the note on `testBuildType` in `tv/build.gradle.kts` for what fails and why.

### Added: Post-R8 verification of the release output

- **What changed** – A new `./gradlew :tv:verifyR8Output` asserts, against R8's own mapping file and the `r8.json` metadata Play reads, that the release build kept what the app needs at runtime. It runs automatically after `bundlePlayRelease` — the point at which a regression would actually ship — and is deliberately not wired into `check`, since it needs a full R8 pass.

- **Why not tests** – Unit tests run on unminified classes and cannot see R8 at all, and running them inside the minified APK is blocked (see the note at `testBuildType`). Every property below fails silently: nothing breaks at build time, and the symptom appears in the field as a crash, a spinner, or an unreadable stack trace.

- **What it checks**
  - Every generated `kotlinx.serialization` serializer is present. The expected set is derived from the source on each run rather than hard-coded, so a new `@Serializable` model is covered the moment it is written. Classes using `@Serializable(with = …)`, sealed hierarchies and `@Serializable object`s are excluded, because none of them produce a `$$serializer` — treating `SortOption`'s ten objects as missing was the first false positive this turned up.
  - The YouTube player's eleven JavaScript bridge methods still carry their original names, since `ayp_youtube_player.html` calls them by name.
  - `SourceFile` and `LineNumberTable` are still kept, so vitals traces keep the line numbers that made the 0.29.0 ANRs diagnosable.
  - The three DEX optimisation percentages stay clear of the 25% floor Play flags, so a future broad keep rule cannot quietly undo what enabling R8 achieved.

- **Proven to fail** – A verification that cannot fail is worse than none, so each check was exercised against a deliberately broken build. Removing `-keepattributes SourceFile` makes it fail with the specific reason rather than a generic error.

- **A useful negative result** – Removing the kotlinx.serialization keep rules entirely does *not* strip any serializer: all 95 survive regardless. The app decodes through `decodeFromString<ConcreteType>()` with reified type parameters, which the compiler resolves to direct `Companion.serializer()` calls, so R8 sees the references statically. Those rules are insurance against a future reflective lookup rather than load-bearing today.

### Changed: R8 is now enabled for release builds

- **What changed** – `isMinifyEnabled` and `isShrinkResources` are now both true for the release build type, so release builds are shrunk, optimised and obfuscated, and unused resources are dropped. Both had been off for the life of the project.

- **Why now** – Play Console flagged SeerrTV under *DEX code optimization*, reporting obfuscation at 1% against a 25% threshold, with a February 2027 deadline and a warning that scores below it "may impact your visibility and publishing capabilities". Play only alerts on apps above 10 MB of uncompressed DEX; SeerrTV was shipping 34.4 MB.

- **The result**, from `BUNDLE-METADATA/com.android.tools/r8.json`, which is the file Play actually reads: obfuscation 1% → **97.1%**, optimisation **96.2%**, shrinking **97.0%**.

- **Size** – Uncompressed DEX 34.4 MB → 5.7 MB. The Play bundle 13.6 MB → 8.6 MB; the sideload APK 14.4 MB → 4.0 MB, of which resource shrinking accounts for the last ~460 KB. That more than absorbs the ~560 KB the baseline profile added, so 0.31.0 ships substantially smaller than 0.30.0 despite gaining the profile.

- **Resource shrinking needed one guard** – `nonMinifiedRelease` is created with `initWith(release)`, which copies `isShrinkResources = true`, and AGP fails the build outright when resource shrinking is enabled without code shrinking. That variant has to stay unminified so the generated baseline profile carries real names, so it sets `isShrinkResources = false` explicitly. Shrinking is safe here because nothing resolves resources by name — there is no `getIdentifier` call in the app — and it does not interact with `bundle { language { enableSplit = false } }`, which governs which locales are packaged per device rather than which resources exist.

- **Keep rules added** to `tv/proguard-rules.pro`, which until now was the untouched new-project template:
  - `-keepattributes SourceFile,LineNumberTable` with `-renamesourcefileattribute SourceFile`, so Play vitals ANR and crash traces still read as `File.kt:123`. The three ANRs analysed for this release were diagnosed from exactly those line numbers; obfuscating them away would have cost more than the bytes saved.
  - The upstream kotlinx.serialization rules — `Companion` fields, `serializer()` on default and named companions, `INSTANCE.serializer()` for serializable objects, and `RuntimeVisibleAnnotations`. SeerrTV has 17 files carrying `@Serializable`, and the generated serializers are only ever reached reflectively, so R8 cannot see the link on its own.
  - `@android.webkit.JavascriptInterface <methods>`. This is redundant with the rule already in `proguard-android-optimize.txt`, which was verified to be doing the work, but it is stated explicitly because the failure mode is silent and expensive to diagnose: the trailer player (androidyoutubeplayer 13.0.0) drives playback from `res/raw/ayp_youtube_player.html`, which calls `YouTubePlayerBridge.sendReady()` and nine siblings *by name* from JavaScript. Rename them and the player never reports ready — it spins forever, with no crash and nothing in logcat pointing at the cause.
  - Nothing was needed for Ktor. `SeerrApiService` builds `HttpClient(OkHttp)` with an explicit engine rather than relying on ServiceLoader discovery, which is the usual reason Ktor breaks under R8. Hilt and Coil ship their own consumer rules. R8 emitted no warnings and produced no `missing_rules.txt`.

- **No interaction with the baseline profile** – The profile is recorded against the unminified `nonMinifiedRelease` variant and AGP rewrites it through R8's mapping, so it does not need regenerating. `r8.json` confirms `isProfileGuidedOptimizationEnabled` and `isDexLayoutOptimizationEnabled` are both still true, with the startup dex split out on its own.

- **Verified on a Google TV emulator** against a live Seerr instance: cold start, browse rows, a detail screen with ratings, release dates, revenue and studios, cast and crew with images and initial-avatar fallbacks, an external trailer hand-off to the YouTube app, and the embedded trailer player used when *Use Trailer WebView* is enabled — which confirms the JavaScript bridge survives obfuscation in practice, not just on paper. Dozens of API responses across `/movie`, `/tv`, `/network` and `/studio` decoded without a single `SerializationException`, `NoSuchMethodError`, `NoClassDefFoundError` or `VerifyError`.

- **Paths not exercised, and why they are low risk anyway** – The request modal, search and issue reporting were not driven, since exercising the first writes to a real Seerr instance. None of them is structurally different from what was tested. `RequestModels` is a plain `@Serializable data class` like the models already proven to decode, and the keep rules match on the annotation rather than naming classes individually, so nothing selects one model over another. Encoding a request body goes through the same `Json` instance and the same generated serializers as decoding a response. Search is the only genuinely different shape — `SearchResult` is a sealed interface — but `SearchResultSerializer` is a `JsonContentPolymorphicSerializer` that branches on the `mediaType` field in the JSON and then calls `Movie.serializer()` / `TV.serializer()` / `Person.serializer()` directly. Those are static references, so it never depends on a class name surviving obfuscation, which is the usual way polymorphic serialization breaks under R8. What remains is the ordinary risk that code nobody ran is code nobody tested.

- **Incidental finding** – The `SerializersModule` in `SeerrApiService` registers `polymorphic(SearchResult::class) { subclass(Movie::class) … }`, which is dead configuration: `@Serializable(with = SearchResultSerializer::class)` on the interface takes precedence, so the module registration is never consulted. Harmless, left alone.

### Fixed: Building Play and direct artifacts in one invocation failed

- **Symptom** – `./gradlew :tv:assemblePlayAppRelease :tv:bundlePlayAppRelease :tv:assembleDirectRelease` failed with *"Task ':tv:printBuildOutputs' uses this output of task ':tv:packagePlayAppRelease' without declaring an explicit or implicit dependency"*. Each task succeeded on its own; only the combination failed — which is unfortunate, because building the Play bundle and the sideload APKs together is exactly what cutting a release looks like.

- **Root cause** – `printBuildOutputs` declared `inputs.dir("outputs/apk")`, so Gradle required an ordering rule against every task that writes into that directory. Only the two direct rename tasks were listed, so any other producer in the same build — `packagePlayAppRelease` among them — tripped validation.

- **Fix** – Dropped the input declaration, which bought nothing: the task has no outputs, is therefore never up to date, and walks the directory itself at execution time. The ordering rule is kept and widened to match `package*` and `rename*` by name rather than listing tasks individually, so the printed list stays complete and new variants are covered automatically.

### Fixed: Estonian "root folder" read as "hair folder"

- **What changed** – Two Estonian strings in the request modal's folder menu were spelled `juuskaust` rather than `juurkaust`. Estonian for root is *juur*, so a root folder is *juurkaust*; *juus* means hair, which made the label read roughly as "hair folder".

- **Where** – Both in `values-et`: `requestModal_folderMenu` (Juuskaust → Juurkaust) and `requestModal_selectRootFolder` (Vali juuskaust → Vali juurkaust).

- **How it surfaced** – Noticed while writing the Play Store release notes, which quote this label back to the user; the notes would otherwise have disagreed with what the app actually shows.

- **Confidence** – The rest of the file uses *juur* correctly elsewhere (*juurdepääs*, access), so this reads as a slip rather than a misunderstanding of the term — but it is still worth a native speaker confirming.

## 0.30.0

### Added: External deep links into a title or a search

- **What changed** – Other apps on the device can now open SeerrTV directly on a title or a search:
  - `seerrtv://details/movie/{tmdbId}` and `seerrtv://details/tv/{tmdbId}`, with an optional `?showRequestModal=true` to open the request modal on arrival
  - `seerrtv://search?query={encodedTitle}`

  Media type and id are validated, empty searches are rejected, and a link that arrives during splash, configuration or profile selection is held until SeerrTV has authenticated and reached a usable screen — so a cold start works the same as a warm one.

- **Back returns to the caller** – In the standard app build, pressing Back on a screen that was opened by another app returns to that app and leaves SeerrTV running in the background, rather than dropping the user onto the main screen of an app they never opened. This is scoped to the exact screen the link opened and applies once; a title opened from the main rows always behaves normally.

- **Launcher builds** – Two differences, both because the launcher flavour is the device's home screen rather than an app sitting on top of one:
  - The launcher manifest replaces the whole activity declaration, so the deep link filters and launch mode are declared there as well. Without that, links resolve only in the app flavour.
  - Back does *not* return to a caller. A home screen sits at the bottom of the task stack, so there is nothing to return to — backgrounding it would surface whatever unrelated app happened to be behind. Back simply returns to the SeerrTV home rows, which in that build are the home screen.

- **`singleTop`, not `singleTask`** – SeerrTV is a single-activity app, so `singleTop` is all that is needed for a repeated link to reach the running instance through `onNewIntent` instead of stacking a second copy. It avoids the task-affinity and task-clearing semantics `singleTask` would have introduced app-wide, which matter for the launcher build in particular.

- **Anyone can send these links** – The filters are `BROWSABLE`, so any app or web page can open one, `showRequestModal=true` included. That modal still requires the user to confirm before anything is requested, and no link can submit a request on its own.

- **Verified on a Google TV emulator**, both flavours: cold start into a title, a link delivered to an already-running app, a search link, Back from a deep-linked screen, Back from an ordinary screen afterwards, and invalid links (bad media type, non-numeric id, empty query) being ignored. The launcher flavour was additionally exercised as the device's actual home screen.

- Credits to [@sp71](https://github.com/sp71) ([#12](https://github.com/devmesh-git/seerrtv/pull/12)), closing [#11](https://github.com/devmesh-git/seerrtv/issues/11).

### Added: Root folders show their free space, and movies can now choose one

- **What changed** – Every entry in the request modal's Root Folder list now shows how much space is available on that folder, formatted with `Formatter.formatFileSize` so the unit and separator follow the device locale. Root folder selection also works for movies for the first time — it was previously gated to TV.

- **Why movies were excluded** – Nothing principled: `RequestModalController` hard-coded `_rootFolders.value = emptyList()` on the Radarr branch and every folder check was written as `mediaType == MediaType.TV && …`, even though `Radarr.rootFolders` was already being deserialised and carried the same `id`/`freeSpace`/`path` shape as Sonarr's. Radarr and Sonarr folders are now normalised into a shared `RootFolderOption`, so one code path serves both.

- **Also changed — the default folder** – The pre-selected folder was previously "whichever one came back first". It is now the folder matching the server's configured `activeDirectory`, for Sonarr as well as Radarr, falling back to the first folder when no path matches. This makes SeerrTV agree with what the server itself considers the default.

- **Behaviour to be aware of** – If you have *Root Folder Selection* enabled in Settings and more than one Radarr root folder, movie requests that previously submitted in one click will now open the request modal so you can pick a folder. Turn off Root Folder Selection to restore one-click behaviour.

- **Known limitation** – Folder counting in `RequestViewModel.getRootFolders` flattens across every server in the tier, so with two Radarr servers the modal can open to offer a choice that a single server would not have needed. The modal itself only ever lists folders belonging to the selected server, so the submitted request is always correct. This shape predates the change and applied to TV already.

- Credits to [@brandonp2412](https://github.com/brandonp2412) ([#10](https://github.com/devmesh-git/seerrtv/pull/10)).

### Fixed: Pull request notifications never reached Discord

- **Symptom** – The `#github` channel received issue notifications reliably but has never posted a pull request, for any PR.

- **Root cause** – Two independent gates, both of which only affect PRs opened from forks — which is every community PR:
  - Workflow runs from outside contributors need manual approval in this repository, so those runs sat queued as `action_required` and never executed at all. PRs #9, #10 and #12 were all still unapproved.
  - On the runs that *were* approved, a `pull_request` event from a fork is denied access to repository secrets, so the Discord webhook value resolved empty and `curl` was handed nothing to post to. That failure was invisible because nothing checked for it.

  Issues originate from this repository, so they passed both gates — which is exactly why they were the only notifications getting through.

- **Fix** – The trigger is now `pull_request_target`, which runs in the base repository context where the webhook value resolves and the fork-approval gate does not apply. This job never checks out pull request code, and the untrusted title and body reach the shell only through environment variables and `toJSON`, never by interpolation — the conditions under which `pull_request_target` is safe. Added `permissions: {}`, since it would otherwise hand the job a read/write token it has no use for.

- **Also** – Dropped `synchronize`, so it no longer fires on every push to an open PR; merged, closed and reopened are now reported distinctly instead of all reading "Opened"; and an empty webhook value now fails the step loudly rather than silently.

- **Note** – This does not retroactively notify for PRs that are already open. Closing and reopening one will exercise it.

### Changed: Dependency updates

- Android Gradle Plugin 9.3.2 → 9.4.0
- Kotlin 2.4.10 → 2.4.20
- KSP 2.3.11 → 2.3.12
- Coil 3.5.0 → 3.6.2
- Compose BOM 2026.08.00 → 2026.09.00
- Gradle Versions Plugin 0.61.0 → 0.62.0

Gradle stays on 9.7.1 — 9.8.0 is only at release candidate.

**Kotlin 2.4.20 has not been assumed to fix the 2.4 suspend `Unit`/`Float` crash.** The `ScrollStateCompat` workaround is still in place and still required: scroll animations must keep going through `animateScrollToCompat` rather than `ScrollState.animateScrollTo`. Whether 2.4.20 makes it unnecessary is a separate question that needs its own test before the workaround is removed.

**Navigation Compose deliberately held at 2.9.8.** Navigation 2.10.0 raised its own `minSdk` to 24, and this app supports API 23 (Android 6.0) — the manifest merger fails outright rather than degrading, so 2.10.x cannot be taken without dropping Android 6.0 devices. There is no intermediate release: 2.9.8 is the last of the 2.9 line, and the whole 2.10 line requires 24.

This is a holding position, not a permanent one. The 2.9 line is finished, so it will stop receiving fixes, and anything depending on newer Navigation is blocked behind the same wall. **Expect to raise `minSdk` to 24 in the near future** — when that happens it needs its own decision and its own release note, since it drops Android 6.0 support that was deliberately added in 0.28.06, along with a README correction to the stated minimum.

### Changed: Less work per Up/Down D-pad move between rows

- **Symptom** – Vertical row navigation was jankier than it needed to be, most visible on lower-powered hardware.

- **Root cause** – `navigateToActiveRow` reset the destination carousel with `forceCarouselReset`, which exists for *data-changing* operations: it emits a synthetic carousel update from `N -> 0`, publishes the reset event, waits, then emits a second update from `0 -> N`. Row navigation changes no data. Worse, every carousel on screen collects `carouselUpdates` and keys a `LaunchedEffect` on it, so each synthetic update restarted effects across all rows — and the one branch that acts on an update (`itemsAfter > itemsBefore` on the selected carousel) performs a scroll reposition that works against the reset-to-zero the navigation had just requested.

- **Fix** – A new `resetCarouselForNavigation` keeps the selection reset, scroll reset and reset animation, and skips the two fake data-change emissions. Destination rows still land on card 0 with the existing animation.

- **Measured** – On a Google TV Streamer, release builds, ART `speed` compilation, identical app data and fixed ADB D-pad workloads with `gfxinfo` frame metrics: a mixed 130-key workload improved from 8.27% to 7.68% janky frames (5-run median), and a vertical-only workload from 16.71% to 12.84% (3-run median). Several other candidate optimisations were tested on the same device and discarded for not surviving the A/B.

- **Still outstanding** – The focus-sync path in `MainScreen` is the same class of pure navigation and still calls `forceCarouselReset`. Left alone in this release to keep the change to the one call site that was benchmarked.

- Credits to [@brandonp2412](https://github.com/brandonp2412) ([#9](https://github.com/devmesh-git/seerrtv/pull/9)).

## 0.29.0

### Added: SeerrTV now honours the server's blocklist and "Hide Available Items"

- **Symptom** – Content on the Seerr blocklist was hidden in the web UI when browsing as a restricted user, but SeerrTV showed it on every row, grid and search result. Force-stopping the app and clearing its cache and data made no difference. Reported by a community member against 0.28.14.

- **Root cause** – Not a configuration problem, and nothing the server could fix: **Seerr filters blocklisted media entirely in its web client.** `/api/v1/discover/*` and `/api/v1/search` return blocklisted titles to every caller, and `ListView`/`MediaSlider`/`useDiscover` drop them before rendering. Two independent layers do it — an always-on permission gate (users without *Manage Blocklist* or *View Blocklist* never see status `BLOCKLISTED`), and the `hideBlocklisted` public setting, which additionally hides them from blocklist managers. Every client has to reproduce both. SeerrTV had never implemented either, so it faithfully displayed everything the API sent — its only acknowledgement of the feature was the "blocked" badge on the card. The sibling `hideAvailable` setting was ignored for the same reason.

- **Fix** –
  - New `MediaVisibility` resolves the current user's rules from their Seerr permissions and the server's public settings, mirroring Seerr's web client one-for-one, including its two asymmetries: search applies only the permission layer, and the settings layer only touches `movie`/`tv` entries.
  - `GET /api/v1/settings/public` is now read for `hideAvailable` / `hideBlocklisted` (falling back to Jellyseerr's legacy `hideBlacklisted` key) after each successful authentication, cached per connection and cleared with the other service caches on a profile or connection change so one user's visibility can never leak to another.
  - The filter is applied in the API layer as results are unwrapped — discover rows, browse grids, genre/keyword/studio/network, custom sliders, similar titles, watchlist and search. Recently Added and the requests list are left untouched, matching the web.
  - Paged loads top up across a few pages when filtering thins a page, and a page that filters down to nothing now advances the page counter instead of being re-requested forever. Search's existing top-up is no longer gated on a media-type filter, since visibility filtering shortens pages the same way.
  - The details screen no longer offers Request (or 4K Request) for a blocklisted title reached by deep link — Seerr rejects such requests server-side, so the button could only ever fail.
  - `Permission.MANAGE_BLACKLIST` / `VIEW_BLACKLIST` renamed to `MANAGE_BLOCKLIST` / `VIEW_BLOCKLIST`, matching Seerr's current naming. Bit values are unchanged.
  - The blocklisted card badge now matches the web app: a red disc with a white ring and a white eye-slash, replacing the old black-and-white prohibition circle (Seerr's `StatusBadgeMini`). Only users allowed to see blocklisted titles ever reach it, since the card is filtered out upstream for everyone else.
  - Covered by `MediaVisibilityFilterTest`.

- **Note for API-key connections** – An API key authenticates as the Seerr admin, and admins legitimately see blocklisted titles in the web UI too. Connect with a per-user login (Local, Jellyfin/Emby or Plex) for per-user blocklist visibility.

- **Overseerr and Jellyseerr** – Overseerr has no blocklist, so the filter is a no-op there. Jellyseerr's legacy `hideBlacklisted` setting key is read as a fallback.

### Fixed: Switching profiles kept showing the previous account's rows

- **Symptom** – Browse as a regular user, switch to an admin, and the home rows still showed exactly what the regular user could see — a blocklisted title stayed hidden until you scrolled up past the top to force a refresh, or waited out the 5 minute cache. Found while testing the blocklist change.

- **Root cause** – The home rows are cached in `SeerrViewModel` behind a 5 minute TTL keyed only on the category, with no notion of *whose* results they hold, and that ViewModel outlives a profile switch: `activateProfile` calls `Activity.recreate()`, which preserves the ViewModel store. The caches were always shared this way, but it was invisible until results started being filtered per user before being cached — a list with the blocklisted titles already removed is not reusable by an account that may see them. Nothing re-requested a load either: `MainScreen` only calls `loadAllCategories` while `isInitialLoad` is true, and that function is itself a no-op once `initialLoadDone` is set.

- **Fix** –
  - `SeerrApiService` publishes `authenticatedUserId`, set only after `auth/me` answers. `SeerrViewModel` keys its caches on it and discards rows, sliders, category cards, media details and watchlist membership when it changes, then reopens `initialLoadDone` / `isInitialLoad` and reloads.
  - Keying on the authenticated user rather than the config change matters for ordering: the config is swapped ~2s before the new session logs in, so refetching at that point would run against a session that has not authenticated yet.
  - `updateConfig` also clears the API service's pagination cursors, which described the previous account's already-filtered result set.

### Fixed: Adding a profile relabelled the profile you already had

- **Symptom** – Add a second profile (e.g. an admin account alongside a regular one) and the profile picker shows two entries with the *same* name and the *same* avatar, with no way to tell them apart. Found on an emulator while testing the blocklist change against an admin account.

- **Root cause** – `ConfigViewModel.validateAndSaveConfig` authenticates first and creates the profile second: `testAuth()` persists the new account's `auth/me` identity, and only afterwards does `appendNewProfileWithValidatedConfig` create the profile and make it active. `syncActiveProfileWithServerUser` wrote that identity to the raw active-profile id — which, during that window, is still the *previous* profile. So the old profile was stamped with the new account's name, initials and remote avatar, and the new profile was then named from the same freshly-saved display name. Credentials were never touched; only the display fields were overwritten, which is why both entries still signed in as different users.

- **Fix** –
  - New `resolveIdentitySyncTargetProfileId` decides where an `auth/me` identity may be written, and returns null while a new-profile creation is pending — that identity belongs to the profile that does not exist yet.
  - Outside that window it resolves through the existing `resolveSettingsTargetProfileId`, so the sync now matches every other profile-scoped write and a stale or missing active id falls back to the first profile instead of skipping silently.
  - The newly created profile now carries the remote avatar explicitly rather than inheriting the global fallback.
  - Profile *switching* was never affected — it sets the active id before authenticating.
  - Covered by `IdentitySyncTargetProfileTest`.

### Fixed: ANR and crash hardening on the startup and resume paths

Carried in this release from earlier troubleshooting work; verified on a Google TV emulator alongside the changes above.

- **Polling kept running while backgrounded** – `MediaDownloadStatus` only stopped its 15-30s download-status poll on `ON_DESTROY`, and a backgrounded details screen is not destroyed, so the app kept hitting the API indefinitely after the user left. It now stops on `ON_STOP` and resumes on `ON_START`. `pause`/`resume` are still deliberately ignored so an external player, trailer, or dialog does not tear the loop down. A `pausedByStop` flag guards against the `ON_START` that `LifecycleRegistry` replays when the observer is registered — without it, polling would start early and the seeding `LaunchedEffect` would no-op against the duplicate-start guard, dropping `initialMediaDetails` and flickering the render.
- **Non-`IOException`s from OkHttp killed the process** – OkHttp's `AsyncCall.run` rethrows a non-`IOException` after it has already delivered `onFailure`, so it reaches the default handler and takes the app down even though the caller was told. The dispatch executor that already handled this for image loading is now a shared `resilientDispatchExecutor` used by both Coil and the Ktor/OkHttp API client; swallowed throwables are recorded to `DiagnosticsLog` rather than dropped.
- **Installed-apps scan ran on the main thread** – each entry costs `loadLabel` + `loadIcon` (opening the other APK and decoding a drawable) plus a binder round trip, and the scan ran on every resume from an external app — precisely during window re-add and focus handoff. `loadInstalledTvAppsWithSavedOrder` now runs it on `Dispatchers.IO`, and the refresh/resume sites launch it separately so it neither blocks nor serialises ahead of the category reload.
- **Media logos never loaded** – `logoPath` is a bare TMDB path and was passed to Coil unprefixed, producing a schemeless URI that matched no fetcher. Also fixes two adjacent string templates that interpolated the object and appended a literal `.logoPath`.

### Changed: Dropped material-icons-extended — 4.1 MB smaller APK

- **Why** – `material-icons-extended` is a 34 MB artifact carrying several thousand icons, and release builds run with `isMinifyEnabled = false`, so every one of them shipped. The app uses twelve icons in total, and only five of them were not already in `material-icons-core`: Bookmark, Movie, Remove, Tv and VisibilityOff.

- **Change** – Those five now live in `AppIcons`, with their vector data copied verbatim from the AndroidX sources (Apache License 2.0) and still built through `materialIcon`/`materialPath` from core, so they render identically. The extended dependency is gone; core is now declared in its own right rather than arriving transitively.

- **Result** – APK 17,960,550 → 13,815,102 bytes (−4.1 MB, −23%); uncompressed dex 57.0 MB → 35.0 MB; `material/icons` references in `classes.dex` 45,574 → 1,153.

- **Adding an icon later** – copy its `materialPath` block from `androidx.compose.material.icons.filled.<Name>` into `AppIcons` rather than reintroducing the dependency.

### Changed: Dependency updates

- Gradle wrapper 9.6.1 → 9.7.1
- Android Gradle Plugin 9.3.1 → 9.3.2
- KSP 2.3.10 → 2.3.11
- androidx.appcompat 1.7.1 → 1.8.0
- Compose BOM 2026.06.01 → 2026.08.00
- Ktor 3.5.1 → 3.5.2
- Gradle Versions Plugin 0.54.0 → 0.61.0, which also moved coordinates from `com.github.ben-manes.versions` to `io.github.ben-manes.versions`

Build-file tidying alongside: the `material-icons-extended` alias is gone from the version catalog now that nothing declares it, and the kotlinx-serialization test dependency uses its catalog alias rather than an interpolated version string.

Kotlin stays on 2.4.10, so the `ScrollStateCompat` workaround for the 2.4 suspend `Unit`/`Float` crash is still required — scroll animations must keep going through `animateScrollToCompat` rather than `ScrollState.animateScrollTo`.

## 0.28.14

### Fixed: Studio and Network grids could become permanently unnavigable

- **Symptom** – Open a studio, scroll down fast, and open a title whose poster hasn't loaded yet. Coming back, the grid no longer responds to the d-pad — no direction moves the highlight and Enter does nothing, though Back still leaves the screen. Reopening the app doesn't help; only rebooting the TV or clearing the app's cache restores it. Also reachable without fast scrolling by opening several titles whose posters hadn't loaded, and applies equally to Networks. Reported against 0.28.13.

- **Root cause** – The discovery grid has no individually focusable cells: the whole screen is a single focus host and every d-pad press is routed by hand, reading its starting row/column back out of `GridPositionManager` and moving only if `requestPositionChange` approves the result. That manager is a process-wide object keyed per screen, while the results behind it belong to one activity-scoped discovery ViewModel that refetches from page 1 whenever another target uses it. A selection saved deep in a 100-item studio therefore outlives the list it described, and against the 20 items that came back every direction computed a row that failed the bounds check — each key silently doing nothing, with no path back to a valid cell. Nothing ever invalidated the entry (`clearScreenState` was never called from anywhere), so it survived activity restarts and only died with the process.

  Two paths fed it. The "load more" spinner is a real grid item, so while a page is in flight `firstVisibleItemIndex` can point past the last result — which is precisely the moment a poster hasn't loaded — and the save on the way to the details screen was refused outright, leaving the screen flagged as "returning from details" with nothing to return to. On the way back, the two restore branches that handle a position they can't use updated only local state and cleared neither that flag nor `pendingScrollRestore`, so the stale selection stayed authoritative while the sticky flags separately suppressed the initial grid focus, the focus-manager sync and the data reload — a deadlock, since restoring needed more items, more items needed scrolling, and scrolling needed focus.

- **Fix** –
  - `requestPositionChange` clamps an out-of-range position instead of refusing it, and refuses only when the screen genuinely has no items. Silent refusal was the failure mode, not the guard.
  - New `getValidSelection` returns the stored selection clamped to what the current list can address — accounting for a short last row — and repairs the stored entry as it goes. Every d-pad handler now resolves its starting point through it, so a stale entry self-heals on the first keypress rather than wedging the screen.
  - The selection is written through to the manager whenever the grid highlight moves, so the highlight and the navigation can no longer disagree about where the cursor is.
  - The position saved on the way out skips the loading spinner, and the screen is flagged as "returning from details" only when a position was actually saved.
  - Every restore branch now terminates: the ones that can't use the saved position fall back to the top of the grid through the manager and clear both flags. The immediate-restore path no longer declares success against a list that hasn't loaded yet.
  - Covered by `GridPositionManagerTest`.

### Fixed: Returning from details lost the discovery grid's scroll position

- **Symptom** – Open a studio (e.g. Walt Disney), scroll down five to ten rows, open a title, then press Back. The grid comes back somewhere else entirely, with the selected title off screen and no visible highlight.

- **Root cause** – `GridPositionManager`'s "returning from details" flag had two consumers with different lifetimes. The restore effect *clears* it as soon as it has restored; the effect that decides whether to (re)load results *reads* it afterwards to answer "am I re-entering the same category?". The restore always won, so the load condition saw `false` and refetched. A non-paged fetch assigns rather than appends, so an 80-item studio collapsed back to page 1 — 20 items — which put the grid's restored scroll index (42) past the end of the list. `LazyVerticalGrid` clamped it to the end of the short list, pagination then rebuilt 40, 60, 80 items behind it, and nothing re-applied the saved position because `pendingScrollRestore` had already been cleared too.

  Confirmed on a Google TV emulator: `🔄 Cleared returning flag for studio_2` → `Initial results loaded: 80 items` → `Movie studio search: loaded 20 items` → `Initial results loaded: 20 items`.

- **Fix** –
  - New `MediaDiscoveryViewModel.isShowingResultsFor(discoveryType, keyword)` answers "am I already showing this target?" from the mode and keyword the ViewModel actually loaded with. The screen's load condition uses that instead of the transient flag, so re-entering the same studio never refetches while switching category still does. Authoritative state, no ordering dependency.
  - The saved position and selection are only applied when the screen is genuinely returning from details, read at composition time before any effect consumes the flag. Entering fresh from the main screen can legitimately refetch from page 1, and a position saved deep in a previous visit would land out of range — the same clamp, reached a different way.

- **Verified on a Google TV emulator**, not by analysis alone: the grid now returns to the exact frame it left, selected title still highlighted, and d-pad navigation continues to work afterwards.

### Fixed: Browse could draw no highlight after its result set shrank

The same stale-selection class as above, found while fixing it. Browse never locked up — it keeps its selection in screen-local state and its Down handler clamps to the last row, so pressing Down always recovered — but the window before that was still wrong.

- **Symptom** – After the browse list was refetched from page 1 (changing filters or sort, or another screen repointing the shared discovery ViewModel), a selection made deep in the previous list pointed at a cell that no longer existed: no visible highlight, and Enter did nothing, until Down was pressed.

- **Fix** –
  - The selection is clamped against the current list whenever the result count changes, so the highlight is never left on a cell that isn't there. Restoring from details validates the saved selection through `getValidSelection` for the same reason — the saved position is a scroll index and doesn't vouch for the stored row/column.
  - The restore path that finds nothing saved now clears the "returning from details" flag. Leaving it set made that effect re-run on every result and loading change, asking for another page each time, and let a later fresh entry believe it was returning and restore a stale scroll position instead of starting at the top.

## 0.28.13

### Fixed: Stale user/server state after process death (external trailer player)

- **Symptom** – Launching an external app (e.g. the YouTube trailer player) can get the process killed on memory-constrained TVs. Android then restores the UI straight back to the details screen without running the splash-time loads (`testAuthentication`, `loadRadarr/SonarrConfiguration`) that normally populate in-memory state — leaving permissions null (silently hiding the Request button) and the 4K capability / request-modal server/profile/folder options empty.

- **Fix** –
  - The Radarr/Sonarr configurations are now persisted after each successful load (`PersistedRadarrCache`/`PersistedSonarrCache` — JSON-persistable snapshots, since the in-memory types carry an `Exception` and can't be `@Serializable`) and restored in the `SeerrApiService` init, together with the saved user info. Later successful loads overwrite the seeds, and the permissions-driven UI reacts since `currentUserInfoState` is snapshot state (0.28.12).
  - Resume-time re-logins now go through `loginAndRefreshUser()`: `login()` only stores the session cookie, and with the splash path skipped nothing else would fetch `auth/me` — so the in-memory user would have kept the seeded/stale value until the next full launch.
  - On connection/profile change the persisted copies are dropped (`clearUserInfo`, `clearServiceCaches`) so a process restart can never seed state from a different server's account.

- **Now reproduced.** 0.28.12 shipped a fix for this report based on analysis alone (a degraded `auth/me` payload), and the symptom survived it. The failing path has since been reproduced on a Google TV emulator and confirmed to be process death, not a degraded payload: open an unavailable title, launch the trailer, `adb shell am kill` the app while YouTube is foreground, then return. On 0.28.12 the screen comes back with `canRequest=false` and only the trailer button; on this build the Request button is intact. The degraded-payload guard from 0.28.12 is still in place — it was simply not what users were hitting.

### Fixed: No focus highlight after returning to the details screen

- **Symptom** – Coming back to the details screen — from the external trailer player, or after the process was killed behind it — left nothing highlighted. Every button rendered, but no white focus ring, so there was no visible cursor to move.

- **Root cause** – `currentFocusArea` was screen-local state mirrored to and from the app-wide `AppFocusManager` by a pair of effects with no notion of which side was authoritative. Both fired on the same change and the manager-to-local direction was debounced, so the initial-focus pick could be clobbered before it was ever drawn. The guards meant to suppress that echo could not distinguish "nothing has been decided yet" from "the user is on the overview text" — both were `FocusArea.OVERVIEW`.

- **Fix** – Returning to the app now re-homes the highlight to the screen's default action button (the Request button when it is available), and the highlight re-homes itself whenever the button it points at stops existing — `buttonFocusOrder` changes while capabilities load, turning `REQUEST_SINGLE` into the split `REQUEST_HD`/`REQUEST_4K` pair, and a stale area draws no highlight at all.

### Changed: The details screen's focus has a single owner

Groundwork for the fix above, and for the two focus bugs below it.

- `MediaDetailsStateManager.currentFocusArea` is now a projection of `AppFocusManager` rather than independent state kept in step with it. Both mirror effects, their five echo-suppression guards and a 10 ms debounce are gone; `FocusArea.NONE` now means exactly one thing — some other surface holds the focus. Every existing assignment still works, writing through to the manager.
- The four effects that each seeded focus for one arrival path (first entry, return from the top bar, return from `PersonScreen`, and a 150 ms timer that corrected capability-driven button changes) collapse into one invariant, driven by the button order actually changing rather than by a timer.
- `FocusArea` ⇄ `DetailsFocusState` translation moves to `ui/focus/DetailsFocusMapping.kt`, exhaustive in both directions, so adding a focus state on either side is a compile error rather than a silently unmapped area.
- Net ~230 lines removed. Verified on a Google TV emulator across every entry path into the screen: fresh navigation, split-button and carousel d-pad movement, the top-bar round trip, modals, `PersonScreen`, back to the main screen, Similar Movies, plain resume, and process death.

### Fixed: Opening a title from Similar Movies had no highlight and kept the previous scroll position

- **Symptom** – Selecting a title from Similar Movies opened it mid-page, scrolled where the previous title had been, with nothing highlighted.

- **Root cause** – `navigateToDetails` pairs `restoreState = true` with `popUpTo { saveState = true }`, and Navigation keys that save/restore by *destination*, not by arguments. The incoming title therefore restored the outgoing title's `rememberSaveable` state — including the "returning from navigation" flag its predecessor had just set on the way out, and its `isFirstEntry = false`. The new screen concluded it was restoring a position, so it neither seeded its focus nor scrolled to the top. (`rememberSaveable`'s leading vararg is `inputs`, not the saved-state key, so passing the media key positionally never scoped the state per title; passing it as `key` is deprecated in favour of positional scoping.)

- **Fix** – The details destination is wrapped in `key(mediaId, mediaType)`, giving each title its own positional identity so nothing carries across. Both `restoreState = true` call sites target this destination, so both are covered.

- A second cause sat behind the same symptom: the incoming screen also inherited the outgoing title's `DetailsScreen(SimilarMedia)` focus, and accepting that as its own left it highlighting a carousel it never chose — which then dragged the auto-scroll down to that carousel instead of opening at the top. A focus carried in from elsewhere now only counts as this screen's when it was genuinely restored for this title.

### Fixed: Back from a title opened via Similar Movies went to the main menu

- **Symptom** – Opening a title from Similar Movies and pressing Back unwound to the main menu instead of returning to the title it was opened from.

- **Root cause** – `navigateToDetails` sets `launchSingleTop = true`. Every other caller comes from a different destination, where that flag is inert, but a details-to-details navigation is already on the details destination — so the new title replaced the previous entry rather than stacking on it, and the parent was gone from the back stack.

- **Fix** – `navigateToDetails` takes a `singleTop` flag; the two details-to-details call sites (the Similar Media d-pad path and the carousel's click handler) pass false. Back now returns to the originating title, restored to the scroll offset and carousel index it saved on the way out — and to its own highlight, which is read from that saved state rather than from the app-wide focus, since the latter now holds whatever the screen being left behind had chosen.

- Restoring the saved scroll offset alone was not enough to make that highlight *visible*: the offset is clamped to `scrollState.maxValue`, which depends on layout that is frequently incomplete when the offset is applied, so the page landed short of where it was left with the highlighted row below the fold — the returning screen looked like it had lost focus entirely. Once the restore settles, the existing auto-scroll is re-run for the restored area, which positions it the same way the d-pad would and does not depend on layout timing.

### Fixed: Searching inside Movies/Series browse returned the other media type and people

- The browse screens search through the multi-search `search` endpoint, which mixes movies, series and people, and passed no type filter — so a title search on Movies surfaced series and cast members.
- `debouncedSearch` now takes an optional media type; the browse screens pass their own and the Search screen keeps passing none. Because filtering a mixed page can leave only a couple of items — too short a grid to scroll, so `loadMore` would never fire — a filtered search pulls further pages until it has a usable batch, capped at 5 pages per load.

### Fixed: Moving up to the Request button left the poster and overview off-screen

- **Symptom** – Scrolling up from the carousels onto the Request button stopped short of the top of the page, so the poster image, title and overview stayed above the viewport.

- **Root cause** – The auto-scroll anchored the page at the top only for the *first* action button and used a fixed 20% offset for everything below it. Any title with a Play button (anything already available) pushes Request off that first position, so it took the 20% branch — far enough down to cut off the header. The index was also computed over focus areas rather than rendered rows, so a split Request/Manage counted as two rows and pushed everything below it one row further down than it actually sits.

- **Fix** – The buttons are grouped by rendered row, and focusing any of the top three rows anchors the page at the top, where the whole column is on screen anyway. Deeper rows in a long column keep the conservative offset, since there the button itself would fall below the fold.

- The 4K half of a split Request was excluded from auto-scroll entirely, which is why the case with *no* other buttons still failed: moving up from the cast row lands on that half, and the exclusion left the page wherever it happened to be. The exclusion existed only because per-focus-area indexing gave the two halves different targets, so moving across the row jumped the page; grouping by row gives them the same target and the exclusion is no longer needed.

### Fixed: Playback retried the wrong media server on every launch (Jellyfin/Emby)

- Jellyfin and Emby are frequently misconfigured as each other. The app already *detected* the correct type when a playback fallback succeeded — and saved it — but the saved value was never read: every playback re-tried the misconfigured type first and paid the fail-then-fallback latency again.
- Playback dispatch now prefers the detected type when the configured type is Jellyfin or Emby (a Plex configuration is never overridden), and `saveMediaServerType` clears the learned value whenever the configured type actually changes, so a reconfiguration can't leave a stale detection behind. The fallback chain is unchanged and still self-corrects.

### Fixed: Browse filters and sort reset when ViewModel state was lost

- Movies/Series browse saved the active filters and sort per screen (`GridPositionManager`) but never read them back — grid *position* survived a return to the screen while filters/sort silently reset to defaults whenever the ViewModel was recreated. The initialization path now restores the saved filters/sort before falling back to defaults.

### Fixed: Missing plural forms in translations

- Spanish, French and Portuguese require a `many` plural quantity (CLDR large-number forms); it was missing from the two splash-screen server-count plurals in all three locales. Added. Removed the irrelevant `one` quantities from Japanese and Chinese (those languages only use `other`).

### Changed: Inspection-driven cleanup (1,026 findings triaged)

Full project inspection in Android Studio; every actionable finding verified against the code before fixing (several were false positives — e.g. Hilt modules flagged "unused", the launcher manifest's `.MainActivity`, and the intentional cleartext network config for LAN servers — and were left alone or suppressed with an explanatory comment).

- **Dead code removed (~450 lines)** – `SettingsModels.kt` (entire file), the unused `RequestStatus`/`IssueStatus` model enums, `UserResponse`, `TopBarMode.SEARCH`, `RequestModalController.RequestStatus.Success/Error`, `SortMenuButton`, `DevMeshBranding`, `getDpadConfigForRoute`, `CommonUtil.formatDate`, the dead `loadPopularMovies/Series` chain and `applySort`/`clearFilters`/`setSort`/`setFilters` in `MediaDiscoveryViewModel`, the never-displayed studio preload (`loadStudios`/`availableStudios` — the studio picker uses the search flow; also saves an API call per movie-filters-drawer open), a vestigial `onLaunchApp` parameter, unused imports/variables, and four unused launcher/banner resources.
- **Correctness of state types** – 12 `mutableStateOf(Int/Float)` converted to `mutableIntStateOf`/`mutableFloatStateOf` (avoids autoboxing on every write).
- **KTX modernization** – 41 `SharedPreferences.edit()` call sites converted to the `edit { }`/`edit(commit = true) { }` extensions (commit-vs-apply semantics preserved), `Uri.parse` → `String.toUri`.
- **kotlin.time Duration API** – 165 legacy `Long`-overload call sites (`delay(300)`, `withTimeout(15000)`, …) converted to `Duration` (`delay(300.milliseconds)`, `withTimeout(15.seconds)`) across ~25 files, with the corresponding `kotlin.time.Duration.Companion` imports.
- **Manifest/resources** – `tools:targetApi` on `networkSecurityConfig` (min SDK 23 vs attribute's API 24), deprecated `package` attribute removed from the direct-flavor manifest, `DiscoveryGrid`'s `modifier` parameter moved to the conventional first-optional position.
- **Style** – redundant qualifiers/labels/`Unit`/type arguments removed (incl. fully-qualified `ca.devmesh.seerrtv.…` references shortened and inferable `MutableStateFlow` type arguments dropped), trivial alias locals inlined, `x = x + y` → `x += y` operator assignments, two-comparison bounds checks → range checks (`positionOnScreen !in 1..maxVisibleItems`), `if (list.isNotEmpty()) list else fallback` → `list.ifEmpty { … }`, subject variables moved into `when (val x = …)`, comment grammar fixes, `SeerrImageAuthHolder` StaticFieldLeak warning suppressed with a comment documenting why it is safe (only ever holds the Hilt `@ApplicationContext`).

### Build tooling

- Gradle 9.5.0 → 9.6.1; KSP 2.3.2 → 2.3.10, which properly supports AGP 9's built-in Kotlin — allowing removal of the experimental `android.disallowKotlinSourceSets=false` escape hatch (and its per-build warning) from `gradle.properties`. AGP 9.3.0 → 9.3.1.
- detekt's lazy apply modernized to `pluginManager.apply(...)`; duplicate Compose BOM declaration dropped (`androidTestImplementation` extends `implementation`, so the androidTest classpath already gets the BOM constraints — verified by dependency resolution); `com.github.ben-manes.versions` 0.53.0 → 0.54.0.
- IDE "Unstable API Usage" warnings suppressed with rationale comments: `dependencyResolutionManagement`/`RepositoriesMode` (settings.gradle.kts) and `enableSplit` (tv/build.gradle.kts) are `@Incubating` but are the standard/only APIs — the former is the Android Studio project template itself, the latter carries the 0.28.11 language fix.

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.13 (versionCode 136); detekt `pluginManager.apply`; duplicate Compose BOM removed.
- `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties` – Tooling bumps above.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Persisted startup caches (seed in `init`, persist on load, clear on connection change); `loginAndRefreshUser()`.
- `tv/src/main/java/ca/devmesh/seerrtv/model/ServiceRadarrResponse.kt`, `ServiceSonarrResponse.kt` – `PersistedRadarrCache`/`PersistedSonarrCache`.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Radarr/Sonarr cache JSON storage; `getSavedUserId`/`clearUserInfo`/`clearServiceCaches`; detected-server-type clear folded into `saveMediaServerType`; KTX `edit` conversions.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` – Playback dispatch prefers the detected Jellyfin/Emby type.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaBrowseScreen.kt` – Restore saved browse filters/sort on initialization.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FiltersDrawer.kt` – Studio preload call removed (search flow only); networks preload unchanged.
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/MediaDiscoveryViewModel.kt` – Dead browse/popular/sort/filter API removed; studio preload state removed.
- `tv/src/main/AndroidManifest.xml`, `tv/src/direct/AndroidManifest.xml` – `tools:targetApi`; deprecated `package` attribute removed.
- `tv/src/main/res/values-{es,fr,pt,ja,zh}/strings.xml` – Plural quantity fixes.
- `tv/src/main/java/ca/devmesh/seerrtv/model/SettingsModels.kt`, `tv/src/main/res/drawable-anydpi/ic_banner*.xml`, `ic_launcher_background` (drawable + color) – **Deleted** (unused).
- ~40 further files under `ui/`, `util/`, `viewmodel/`, `navigation/`, plus `MainActivity.kt` – Mechanical cleanup per the inspection section (dead code, state types, KTX, Duration API, style).

---

## 0.28.12

### Fixed: Request button disappeared after watching a trailer in the external YouTube app

- **Symptom** – On the details screen, with the trailer player set to YouTube (external app): watch a trailer, return to the app, and the Request button is gone — only "Add to watchlist" and "Watch trailer" remain. The in-app trailer player was unaffected.

- **Root cause** – Returning from the external app pauses and resumes the activity, and `ON_RESUME` runs `checkAndRefreshTokenIfNeeded()`, which re-fetches `auth/me` and re-persists the user. That path stored `user.permissions ?: 0`. `SafeIntSerializer` returns null for any permissions value it cannot decode as an integer (absent field, non-numeric, out-of-range), so one degraded `auth/me` payload silently stripped every permission in memory. `CommonUtil.canRequest` then returned false and the Request button's visibility gate (`getActionButtonStates`) hid it. The in-app player never pauses the activity, so `ON_RESUME` never fires — matching the repro exactly. A second latent defect compounded it: `getCurrentUserPermissions()` was a plain getter over a plain var, so nothing recomposed when permissions changed — a late or corrected value could never bring the button back without leaving the screen.

- **Fix** –
  - `persistAuthenticatedUser` resolves permissions through `resolveRefreshedPermissions(fresh, lastKnown)`: an unreadable/absent value falls back to the last known permissions (in-memory first, then the value `saveUserInfo` had persisted, id-matched) instead of degrading to 0. An explicit 0 from the server is still respected — only null falls back.
  - When the fallback engages, a Diagnostics entry is recorded (Settings > Diagnostics), so the degraded-payload case is observable on an affected user's device instead of inferred.
  - `currentUserInfoState` is now Compose snapshot state, so composables that read the current user's permissions during composition — the Request-button gate on the details screen — recompose when the resume-time refresh updates them.
  - `SharedPreferencesUtil.getSavedUserPermissions()` is new; the permissions value has been *saved* since the field existed but was never read back.

- **Honestly stated** – the null-permissions trigger was established by analysis, not reproduced on a device; a healthy backend returns a clean integer and never hits the degrade path. The fix removes the only code path that can zero permissions outside a real login, and the new Diagnostics entry makes the degraded-payload case observable in the field instead of inferred.

- `ResolveRefreshedPermissionsTest` (4 cases) pins the fallback rule, including the explicit-0-wins asymmetry.

### Fixed: Movies/Series browse grid empty ("No results found") after using main-menu search

- **Symptom** – Search from the main menu, open a result's details, back out to the main screen, then enter the Movies or Series menu: the grid is empty with "No results found / Try a different search term", even though the search box is empty and no filters are active.

- **Root cause** – The main-menu search stores its query (`currentQuery`) on the activity-shared `MediaDiscoveryViewModel`, and nothing clears it on leaving the search screen. The browse loaders passed that stale query into `browseMedia`, which appended `query=<term>` to `discover/movies|tv` — and the server's OpenAPI validation **rejects `query` as an unknown parameter on the discover routes**, failing the entire request (verified live: `discover/movies?query=avengers` → `{"message":"Unknown query parameter 'query'"}`). The error path clears the results list, producing the empty grid. Any main-menu search poisoned every subsequent browse visit until the process restarted.

- **Fix** – Removed the `query` plumbing from the browse path entirely (`browseMedia` no longer accepts or sends a query; the loaders no longer read `currentQuery`). Text search was never the discover routes' job: typed queries in the browse screens already flow through `debouncedSearch` → the `search` endpoint, which works. The browse screen's query effect now only reloads the grid when the box is *cleared*, instead of also firing a browse reload for typed queries — that reload raced the debounced search and could overwrite its results with unfiltered discover data.

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.12 (versionCode 135).
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – `persistAuthenticatedUser` permission fallback + Diagnostics entry; `currentUserInfoState` as snapshot state; top-level `resolveRefreshedPermissions`; drop the rejected `query` parameter from `browseMedia`.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Add `getSavedUserPermissions` (id-matched read-back of the value `saveUserInfo` persists).
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/MediaDiscoveryViewModel.kt` – Browse loaders no longer pass the shared search query into `browseMedia`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaBrowseScreen.kt` – Browse reload only on cleared search box; typed queries stay on the `search`-endpoint path.
- `tv/src/test/java/ca/devmesh/seerrtv/data/ResolveRefreshedPermissionsTest.kt` – **New.**

---

## 0.28.11

### Fixed: App Language had no effect on Play Store installs

- **Symptom** – Changing **Settings > App Language** saved the setting and showed the new value, but every menu, label and dialog stayed in the device's system language. Reported on a Chromecast with Google TV; reproducible on any Play-installed device. Sideloaded (direct APK) installs were never affected, which is why this survived local testing — a direct APK is universal and carries all nine translations.

- **Root cause — packaging, not code.** Android App Bundles split resources by language by default, and Play installs only the split matching the device's system locale. On an English device the Play build installs `base-master`, `config.arm64_v8a`, `config.xhdpi` and **`config.en`** — no `values-es/`, `values-de/`, or any other translation is present on disk. The app switched its configuration locale correctly; the resource system had nothing to resolve against and fell back to the base (English) resources. The saved setting still rendered its own label correctly, because that label is itself a base-English string — hence "the setting took but the menu stayed in English."

- **Fix** – `bundle { language { enableSplit = false } }` in `tv/build.gradle.kts`. Every translation now ships in the base APK to every device. Verified with bundletool against a connected device: the language split is gone from the generated APK set, and `base-master.apk` now carries `de es et fr hu ja nl pt zh`. Cost is **+872 KB** (57.4 MB → 58.3 MB base APK, +1.5%).

- **Why not the per-app-language API** – `AppCompatDelegate.setApplicationLocales()` with `android:localeConfig` makes Play fetch the needed language split on demand, which would avoid the size cost. It only works on **API 33+**. SeerrTV's own target devices sit below that line — NVIDIA Shield is Android 11 (API 30) and Chromecast with Google TV is Android 12 (API 31) — so it would have fixed neither. Disabling the split is the only approach that covers the actual install base. Worth revisiting if minSdk ever rises to 33.

- **Not a regression from the 0.28.06 locale work.** Verified by building the Play bundle from 0.28.05 (pre-i18n-release) and running the same bundletool device-targeting: it produces the identical split set, `config.en` only. 0.28.05 already shipped eight translations, and its Play build stripped them the same way. No `enableSplit` or `bundle.language` setting has ever existed in this repository, so every Play build since the first has behaved this way. 0.28.06 is simply when the app gained enough translation coverage for anyone to look.

- **Reproduced and verified end to end** on an API 31 Google TV emulator, installing each bundle the way Play would (`bundletool build-apks --connected-device` + `install-apks`), same version and same keypresses in both runs:
  - Before: `splits=[base, config.arm64_v8a, config.en, config.xhdpi]` — selecting Spanish leaves the UI in English.
  - After: `splits=[base, config.arm64_v8a, config.xhdpi]` — selecting Spanish renders Spanish immediately.
- The locale mechanism itself (`MainActivity.attachBaseContext` → `LocaleContextWrapper` → `recreate()`) was confirmed working throughout, on API 31 and API 36, with one profile and with two, in both directions, and in combination with a Discovery Language change.

- **Existing installs need the new Play release.** There is no client-side remedy for an already-installed build — the strings are genuinely absent from the device.

### Fixed: profile settings could be written where nothing reads them

- Found while investigating the above; a separate defect with the same outward symptom, so worth closing while it was in view.
- **All six profile-scoped settings** — app language, discovery language, default streaming region, folder selection, clock format and trailer player — were **read** through `getActiveProfile()`, which falls back to the first profile when `active_profile_id` is missing or names a deleted profile. The **setters** required an exact id match instead. In that fallback state a write fell through to the legacy global key, which the getters ignore whenever any profile exists: the setting appeared to save, every read returned the old profile value, and the change only surfaced on the next cold start, when `ensureProfilesInitialized` migrated the stale global key into the first profile.
- Both sides now resolve through one `resolveSettingsTargetProfileId(profiles, activeId)` helper, so a write always lands on the profile a read would resolve to. The legacy global keys remain the destination only when there are no profiles at all.
- **Severity, honestly stated**: not the reported bug, and possibly not reachable through the UI today — `ensureProfilesInitialized` repairs a stale `active_profile_id` on every `onCreate`, so the window closes before Settings is reachable. That repair is the only thing standing between this asymmetry and a silently-dropped setting, which is too load-bearing for an invariant that can simply hold on both sides.
- `SettingsTargetProfileTest` (7 cases) pins the resolution rule and the read/write invariant across every id state, and encodes the pre-fix predicate to document which cases actually diverged rather than assuming them.

### Fixed: an unreadable profiles blob destroyed every saved profile

- `getProfiles()` returned an empty list both when there were genuinely no profiles **and** when the stored JSON failed to decode. `ensureProfilesInitialized` responds to "no profiles" by **deleting** `profiles_json` and clearing the active id — so a single unreadable blob permanently destroyed every profile, its embedded server config, and all six of its settings. `UserProfile` and its embedded `SeerrConfig` have nine required fields with no defaults, so a partial write or any field added later without a default is enough to trigger it.
- Decoding now goes through `decodeProfiles()`, which returns null for unreadable input and an empty list only for a genuinely empty one. `ensureProfilesInitialized` clears the stored JSON only in the latter case; for an unreadable blob it logs and bails out, leaving the data on disk where a later build can still read it. The user sees first-run setup for that launch, but nothing is lost.
- **Demonstrated on device**, same corrupt blob seeded into both builds on an API 31 emulator: 0.28.10 removed `profiles_json` from storage entirely (**destroyed**); 0.28.11 left the original bytes intact (**preserved**).
- **Not known to have affected anyone.** `is_submitted` and `created_at` have been required since the initial release (v0.26.3), which predates profiles JSON (0.28.01), so no blob written by any shipped version is missing them. This closes the mechanism before a future field change opens it.

### Verified: upgrades preserve saved settings

Exercised as real in-place installs on an API 31 Google TV emulator, not reasoned about:

- **0.28.10 → 0.28.11 with existing profiles** – both profiles survive with all six settings byte-identical (`app_language`, `discovery_language`, `default_streaming_region`, `folder_selection_enabled`, `use_24_hour_clock`, `use_trailer_webview`), active profile id unchanged, and the UI renders in the stored language — confirming the values are *read*, not merely retained on disk.
- **Pre-profiles install (legacy global keys only) → 0.28.11** – migrates into a single profile with every setting preserved and the legacy globals cleaned up, exactly as before.
- No storage key was added, removed or renamed anywhere in this release, and no `@Serializable` model changed, so the on-disk schema is identical to 0.28.10. `ProfileStorageCompatTest` pins a real 0.28.10-shaped blob against the models so a future field change fails the build instead of the upgrade.

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.11 (versionCode 134); `bundle { language { enableSplit = false } }`; `testOptions.unitTests.isReturnDefaultValues` so tests can exercise paths that log.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Add `resolveSettingsTargetProfileId`; route all six profile-setting setters through it so writes and reads resolve the same profile. Add `decodeProfiles()` and stop `ensureProfilesInitialized` from deleting a profiles blob it merely failed to read.
- `tv/src/test/java/ca/devmesh/seerrtv/util/SettingsTargetProfileTest.kt` – **New.**
- `tv/src/test/java/ca/devmesh/seerrtv/util/ProfileStorageCompatTest.kt` – **New.**

---

## 0.28.10

### Fixed two crashes reported against 0.28.08

- **`IndexOutOfBoundsException: Empty list doesn't contain element at index 0` in the filters drawer** – `FilterMultiListSelection` indexed `items[index]` in its Enter handler without a bounds check. When the list is empty, `maxIndex` is `-1` while `selectedIndex` is still `0`, so pressing Enter indexed into an empty list and crashed. The dominant trigger was the genre-filter list, which 0.28.06–0.28.08 left **permanently empty** via the `HttpResponse` decode regression fixed in 0.28.09 — so a user opening Browse → Filters → Genres and pressing OK crashed every time. 0.28.09 removed that trigger but not the defect: the same component also backs **Content Ratings** and **Networks**, and any network failure re-opens the same hole. Now guarded with `items.getOrNull(index)`.
- **`IllegalArgumentException` from `okhttp3.HttpUrl$Builder.host`** – `AvatarUrlResolver` handed avatar URLs to Coil with no host validation. Proven by unit test against the old code: `http://exa mple.com/a.png` (space in host) passed through verbatim, a blank configured hostname produced the hostless `http:/avatarproxy/abc` (because `"http://".trimEnd('/')` collapses to `"http:"`), and bare `http://` passed through as-is. Coil loads via `OkHttpNetworkFetcherFactory` on OkHttp's async dispatcher, and OkHttp **rethrows** non-`IOException` throwables out of `AsyncCall.run` — so an invalid host at connection time killed the process and Coil could not catch it. `AvatarUrlResolver` now validates before returning: http(s) scheme only, explicit authority required, and the host re-run through `HttpUrl.Builder.host` — the exact call `okhttp3.Address` makes at connection time. Anything invalid resolves to `null`, which callers already treat as "no remote avatar".
  - Note the explicit-authority check is load-bearing beyond the crash: OkHttp's parser is lenient and *repairs* `http:/avatarproxy/abc` into host `avatarproxy`, so parsing alone would have silently connected to a host the user never configured.
  - **Attribution caveat.** A systematic probe of 17 host shapes (spaces, tabs, `%20`, `%2F`, empty labels, IPv6 zone IDs, over-long hosts) found **no** input where `toHttpUrlOrNull` succeeds but `HttpUrl.Builder.host` then throws — OkHttp rejects malformed hosts at *parse* time, synchronously, where Coil catches them. So while the resolver hardening is a genuine fix, it is **not** confirmed to be the source of the reported crash. The mitigation below is what actually defuses that crash class.

- **A failed image load can no longer kill the app** – Coil's OkHttp dispatcher now runs on threads with an `UncaughtExceptionHandler`. `AsyncCall.run` delivers `onFailure` to the caller and then *rethrows* any non-`IOException`, which reaches Android's default handler and terminates the process — that is how one bad image URL became a crash. By the time it rethrows, the load has already failed cleanly and Coil has shown its error state, so the rethrow buys nothing; it is now logged and swallowed. This defuses the whole crash class without needing to identify the offending URL, which matters because the exact input could not be reproduced. The executor otherwise mirrors OkHttp's own (unbounded, 60s keep-alive, `SynchronousQueue`); only the thread factory differs.

- **API requests are no longer issued when no server is configured** – `buildApiUrl` produces `http:///api/v1` for a blank hostname, and OkHttp silently *repairs* that into a request against a host literally named `api` rather than failing. `executeApiCall` and `executeApiCallWithRetry` now short-circuit with a clear error when the configured hostname is blank. `raw` calls are exempt, since Plex auth and browser-based setup use absolute URLs and must work before a server exists. The check deliberately lives at request time rather than in `buildApiUrl`: that runs from a field initializer, and Hilt constructs the service with an empty hostname on every fresh install, so rejecting blanks there would crash first launch.

### New: Settings > Diagnostics

- **The app now records problems it survives, and shows them to the user** – Several failures are deliberately non-fatal, which also means they never reach Play Console (it only reports fatal crashes). A new **Settings > Diagnostics** screen lists what went wrong, newest first; pressing OK on an entry opens the full record — category, exact timestamp, app version, repeat count, and the underlying error/stack — laid out to be photographed off the TV and posted for support. A Clear action wipes the log behind a confirmation that defaults to *Cancel*.
- **Recorded automatically from the paths that actually fail**: image requests that would previously have killed the process; network exceptions (`handleApiException`); HTTP error responses, which are the most common real failure and never reached the exception handler at all because an error *status* is a normal response; response bodies the app cannot parse (Overseerr/Jellyseerr version drift); and failed session re-sign-in, which users experience as being signed out for no reason. Benign 404s are excluded — they short-circuit earlier.
- **Records are redacted before they are stored**, because they are meant to be shared publicly: the user's own server origin is replaced with `<server>`, and credential-bearing query parameters are masked. Repeats of the same problem within a minute collapse into one entry with a count, so a flapping server cannot flush the log; capped at 50 entries.
- Fully localised: all 18 new strings are translated into every supported language (de, es, et, fr, hu, ja, nl, pt, zh), verified in the compiled APK with format specifiers preserved.
- Also fixed while building this: a single Back press invoked `handleBack()` **twice** on the Settings screen — `handleKeyEvent` consumed the KeyDown while the un-consumed KeyUp still reached the activity and fired the `BackHandler`. Harmless when back only toggled one flag, but it skipped a level once there was a record to close first. The BackHandler now goes through `handleBackFromSystem()`, which swallows the echo of a press already handled.

### Tests

- `AvatarUrlResolverTest` (9 cases) covers pass-through, origin joining, protocol-relative URLs, and every invalid-host shape above. Written against the pre-fix code first, where 4 cases failed — confirming the defect rather than assuming it.

### Dependencies

- **AGP `9.2.1` → `9.3.0`**, **Gradle `9.4.1` → `9.5.0`**, and `org.gradle.tooling.parallel=true` for Gradle 9.4+ parallel sync. Build-tooling only — no app code or runtime behaviour depends on these. Verified with clean debug and release builds plus the full unit-test suite.

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.10 (versionCode 133).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FiltersDrawer.kt` – Bounds-guard the `FilterMultiListSelection` Enter handler.
- `tv/src/main/java/ca/devmesh/seerrtv/util/AvatarUrlResolver.kt` – Validate resolved URLs; reject non-http(s) schemes, missing authority, and hosts OkHttp cannot connect to.
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – Coil's OkHttp dispatcher runs on threads with an `UncaughtExceptionHandler` so a failed image request cannot terminate the process.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Short-circuit API calls when no server is configured; document why `buildApiUrl` stays lenient.
- `tv/src/main/java/ca/devmesh/seerrtv/util/DiagnosticsLog.kt` – **New.** Persisted, capped, deduped log of recorded problems.
- `tv/src/main/res/values/strings.xml` and all nine `values-*/strings.xml` – Diagnostics strings, translated.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsScreen.kt` – Diagnostics menu entry, list and detail views, clear-with-confirmation; `handleBackFromSystem()` to collapse the duplicate Back dispatch.
- `tv/src/test/java/ca/devmesh/seerrtv/util/AvatarUrlResolverTest.kt` – **New.**

---

## 0.28.09

### Fixed the "Error loading media" on the home-screen Genres rows (regression in 0.28.06)

- **Root cause** – 0.28.06 rewrote the success branch of the generic `executeApiCall` to read the body as text and `json.decodeFromString<T>(...)` it. That silently broke the four genre endpoints, which request `executeApiCall<HttpResponse>`: Ktor special-cases `HttpResponse` in `body()`, but `decodeFromString<HttpResponse>` cannot — `HttpResponse` is an interface with no serializer — so the reified serializer lookup threw `SerializationException` at runtime, which the new `catch` swallowed into `ApiResult.Error`. It compiled because `T` is a reified type parameter. Of the nine `executeApiCall<HttpResponse>` call sites, the five `raw = true` ones return early and were unaffected; the only four non-raw ones are all genre endpoints (`discover/genreslider/movie|tv` for the home carousel, `genres/movie|tv` for the browse filter drawer), so the failure presented as exactly "the Genres rows are broken and nothing else." The browse genre-filter list was silently empty from the same cause.
- **Fix** – Added an `HttpResponse::class -> ApiResult.Success(response as T)` branch to the success path (restoring the pre-0.28.06 `response.body()` behavior), in **both** `executeApiCall` and its retry twin `executeApiCallWithRetry` — the retry copy carries the identical bug and runs after a session token refresh, so fixing only the first would have left the rows broken for session-auth users whose token expired mid-session. The four genre callers were then refactored to decode `List<GenreResponse>` directly instead of the `HttpResponse` + manual `bodyAsText()` + duplicate parse handling.

### Fixed `language=` query-parameter misuse on `discover/movies` / `discover/tv` (non-English users)

- **Root cause** – On the `discover/movies` and `discover/tv` routes the Seerr server binds `language` to the **original-language filter** (`originalLanguage: query.language` → TMDB `with_original_language`), *not* the display locale — display on those two routes comes from the account setting (`req.locale`) and cannot be overridden per-request. Every other discover/detail route uses the opposite precedence (`req.query.language ?? req.locale`), so `language=` there is the display locale. The app assumed the display-locale meaning everywhere. For non-English users this silently filtered core rows — **Popular Movies, Popular Series, Upcoming Movies, Upcoming Series**, plus genre browse, keyword browse, and matching custom sliders — down to titles whose *original* language matched the user's discovery language. Verified against jellyseerr/overseerr `server/routes/discover.ts`.
- **Fix** – New `appendDisplayLocale(endpoint, locale)` helper encodes the per-route rule in one place: no-op for English, refuse the two collision routes, otherwise append `language=<locale>` with the correct `?`/`&` separator (also removing the previous hand-picked-separator fragility). All 19 localized discover/detail call sites route through it. URLs for every previously-working route are byte-identical; only the collision routes changed.

### Removed the bogus `server|` prefix on the original-language browse filter

- The browse "Original Language" filter sent `language=server%7C<code>` (e.g. `language=server%7Cja`). `server` is a sentinel in the Seerr **web UI's** language dropdown meaning "use account default"; a frontend bug lets it leak into the query string, and the app hardcoded it. The API has no such token and forwarded it to TMDB verbatim, matching nothing — so the filter never worked. Now sends a bare `language=ja`.

### Unified media-content endpoints onto the Discovery Language setting

- The app has two language settings: **App Language** ("Current app language", the UI) and **Discovery Language** ("Language used for discovery content"). Movie/TV details, similar, search, and person-credits calls were using the App/UI language while browse used Discovery Language, so a user with different values saw browse rows and detail pages in different languages. These four endpoint groups now use `getDiscoveryLanguage()` like the rest of the discovery content, matching the setting's stated purpose. Removed the now-unused `getCurrentLanguage()` and its `Locale` import. *(Behavioral change: detail/search/person screens now follow Discovery Language rather than the app UI language.)*
- **Inherent remaining split (Seerr API limitation, not a bug):** on `discover/movies` / `discover/tv` (Popular, Upcoming, genre/keyword browse) the display language is fixed to the user's **Seerr account locale** server-side and cannot be set by the app, since that parameter slot is the original-language filter. All other content follows Discovery Language.

### Tests

- `AppendDisplayLocaleTest` (12 cases) pins both sides of the per-route language rule, locking the exact URL for each endpoint shape so the collision cannot be reintroduced.
- `GenreResponseSerializationTest` (4 cases) pins the two genre response shapes (`genreslider` with backdrops, `genres/*` without) through the shared decode path.

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.09 (versionCode 132).
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – `HttpResponse` branch in `executeApiCall` + `executeApiCallWithRetry`; four genre callers decode `List<GenreResponse>` directly; new `appendDisplayLocale()` helper with all 19 localized call sites routed through it; `browseMedia` no longer sends the discovery locale on `discover/movies|tv` and sends a bare original-language filter code; detail/search/person switched to Discovery Language; removed `getCurrentLanguage()` and the `androidx.compose.ui.text.intl.Locale` import.
- `tv/src/test/java/ca/devmesh/seerrtv/data/AppendDisplayLocaleTest.kt` – **New.** Per-route `language=` rule.
- `tv/src/test/java/ca/devmesh/seerrtv/data/GenreResponseSerializationTest.kt` – **New.** Genre response decode.

### Dependencies

- **Kotlin `2.4.0` → `2.4.10`** (Compose compiler plugin tracks it in lockstep). Patch release over the 2.4.0 compiler that caused the 0.28.06–0.28.08 codegen crashes; the `animateScrollToCompat` workaround remains in place regardless. **Hilt `2.60` → `2.60.1`** (patch bugfix). **error_prone_annotations `2.47.0` → `2.50.0`** (compile-time-only, `CLASS` retention — no runtime impact). KSP unchanged (`2.3.2`). Verified: clean debug **and** release builds pass (compile → R8/lintVital → sign), all unit tests green, versions resolve with no conflicts or downgrades.

---

## 0.28.08

### Actually fixed the media-details `ClassCastException` crash

- **`java.lang.Float cannot be cast to kotlin.Unit`** – The crash 0.28.07 tried to fix. The real cause sits at the boundary between the Kotlin 2.4.0 compiler (new in 0.28.06) and Compose Foundation: `ScrollState.animateScrollTo` is declared to return `Unit` but is compiled as a **tail call** to `animateScrollBy` (which returns `Float`) — it has no coroutine state machine of its own, so whenever the scroll actually suspends, the *caller* is resumed with `animateScrollBy`'s boxed `Float` instead of `Unit` (verified by disassembling foundation 1.11.1 and 1.11.4 — identical bytecode, so this was always true). That is legal under the long-standing coroutines codegen convention that callers ignore the resumed value of `Unit`-returning suspend calls. **Kotlin 2.4.0 broke that convention**: at some resume sites it emits `checkcast kotlin/Unit` on the resumed value, which crashes when the value is the `Float`. In this app the compiler emitted the cast at two of the nine `animateScrollTo` resume points inside `MediaDetails`' auto-scroll `LaunchedEffect` — including the Cast-section branch users hit constantly.
- **Fix** – New `ScrollState.animateScrollToCompat()` (in `ScrollStateCompat.kt`) that calls `animateScrollBy((target - value).toFloat())` directly — the exact delta math `animateScrollTo` performs internally. Because `animateScrollBy`'s declared return type (`Float`) matches the value it actually resumes with, the compiler can never emit a `Unit` cast at any call site. All 13 `ScrollState.animateScrollTo` call sites app-wide (`MediaDetails`, `RequestActionModal`, `SplashScreen`) were switched to the compat helper. Scroll behavior is unchanged.
- **Verified at the bytecode level** – The exact continuation class from the crash report (`MediaDetails$18$11$1`) now contains **zero** `checkcast kotlin/Unit` instructions (previously two), every resume path either discards the result or unboxes the expected `Float`, and no reference to `animateScrollTo` remains in any compiled class.
- **App-wide audit for the same bug class** – Scanned the bytecode of all compiled suspend methods for resume-path `kotlin/Unit` casts and audited every suspend callee feeding them (`LazyListState.animateScrollToItem`, `SeerrViewModel.loadCategory` / `loadCategoryCards` / `updateRequestStatus`). All have their own coroutine state machines and genuinely resume with `Unit` — `ScrollState.animateScrollTo` was the only tail-call-elided, dishonestly-typed callee in the app.
- Also folded in from the 0.28.08 work-in-progress: the auto-scroll percentage targets now use a shared integer helper (`scrollTargetPercent`) instead of four inline `Float` computations (cleanup; same offsets).

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.08 (versionCode 131).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/ScrollStateCompat.kt` – **New.** `animateScrollToCompat()`, the crash-proof replacement for `ScrollState.animateScrollTo` (documented in detail; do not revert to `animateScrollTo` while building with Kotlin 2.4.x).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` – All 9 auto-scroll call sites switched to `animateScrollToCompat`; added the `scrollTargetPercent()` integer helper.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/RequestActionModal.kt`, `SplashScreen.kt` – Remaining `animateScrollTo` call sites switched to `animateScrollToCompat`.

---

## 0.28.07

### Fixed a widespread `ClassCastException` crash (regression in 0.28.06)

- **Duplicate Compose classes on the classpath** – The 0.28.06 bump to Coil `3.5.0` pulled `io.coil-kt.coil3:coil-compose`, a Kotlin-Multiplatform artifact whose Android variant resolved to JetBrains **Compose Multiplatform** (`org.jetbrains.compose.*:1.11.1`) rather than redirecting to AndroidX — Gradle selected the plain-JVM variant (`platform.type: jvm` provided vs `androidJvm` requested). Those artifacts ship their own copies of the `androidx.compose.*` classes, so the app shipped **two definitions** of core Compose types (`ScrollState`, animation, runtime) alongside the real AndroidX `1.11.4` ones. When the scroll-animation coroutine resumed and a value produced by one copy of a class was cast to the other, the runtime threw a `ClassCastException` — surfacing on an innocent `scrollState.animateScrollTo(...)` call in `MediaDetails` and firing non-deterministically across devices. Fixed by excluding the four leaking `org.jetbrains.compose.*` groups from the Coil dependency; the BOM-managed AndroidX Compose artifacts provide the identical classes Coil compiles against. Verified that no `org.jetbrains.compose` artifact remains on either the runtime or compile classpath.
- **Let the Compose BOM manage `foundation`/`ui`** – Removed the explicit `androidx.compose.foundation`/`androidx.compose.ui` version pins from the version catalog so all Compose artifacts move in lockstep with the BOM (they already resolved to `1.11.4`, so behavior is unchanged — this prevents a future version skew).

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.07 (versionCode 130); excluded the `org.jetbrains.compose.{runtime,foundation,animation,ui}` groups from `coil-compose`.
- `gradle/libs.versions.toml` – Dropped the explicit `foundation`/`ui` version entries and their `version.ref` pins so the Compose BOM governs them.

---

## 0.28.06

### Hungarian (HU) Language Support

- **Full UI Localization** – Added comprehensive Hungarian translations for the entire application interface (over 450 strings).
- **Settings Integration** – Hungarian is now selectable as both an Application Language and a Discovery Language in the settings menu.
- **First-run Wizard** – Registered Hungarian (and the previously missing Estonian) in the initial language selection shown during setup.
- **Supported Languages** – Registered the Hungarian locale (`hu`) in the core language management system to ensure persistence across sessions.
- **Localized Language Names** – Added the localized name for Hungarian to every existing locale's picker (e.g. "Ungarisch", "Hongrois", "匈牙利语"), and backfilled the previously missing Estonian name across those same locales.

### Resilient User Deserialization

- **Malformed-field tolerance** – The `User` model now decodes its nullable integer fields through a new `SafeIntSerializer`. Some Seerr/Overseerr/Jellyseerr backends return quota and permission values in loosely-typed forms — a JSON string like `"15"` instead of the number `15`, a non-numeric placeholder string, or `null`. Previously any of these threw a `SerializationException` that failed the entire user parse and broke profile loading. The serializer now coerces numeric strings to `Int`, and falls back to `null` (instead of crashing) for non-numeric or unexpected values.
- **Fields covered** – `permissions`, `userType`, `plexId`, `movieQuotaLimit`, `movieQuotaDays`, `tvQuotaLimit`, `tvQuotaDays`, and `requestCount`.
- **Optional required fields** – `createdAt`, `updatedAt`, and `displayName` are no longer mandatory during deserialization (`createdAt`/`updatedAt` default to `null`, `displayName` to `""`). A Seerr `/auth/me` response that omits any of these no longer aborts the parse and breaks first-time setup, which authenticates by validating the session against `/auth/me`. Fixes a reported "quotalimit in json" setup failure after migrating from Overseerr to Seerr (affected both API-key and Plex login).
- **Friendlier auth error** – When `/auth/me` returns a shape the client can't parse, setup now shows a localized "server returned an unexpected response / may be running an incompatible version" message (`auth_error_unexpected_response`, translated across all locales) instead of surfacing the raw `SerializationException` text.
- **Diagnosable parse failures** – API responses are now decoded from text, so a deserialization failure logs the raw JSON body (debug builds only, to avoid leaking tokens/PII in release logs) for backend-shape diagnosis.
- **Test coverage** – Added `UserSerializationTest` exercising valid integers, nulls, corrupted (non-numeric) strings, numeric strings, and an `/auth/me` payload that omits `createdAt`/`updatedAt`/`displayName`, to lock in the graceful-degradation behavior.

### Wider Android TV Compatibility

- **Lowered minimum Android version to 6.0 (API 23)** – The build declared `minSdk = 25` (Android 7.1), so Android 6.0 devices were rejected at install time with `INSTALL_FAILED_OLDER_SDK` / "problem parsing the package." `minSdk` is now 23, the lowest level the remaining dependency set supports (`androidx.hilt:hilt-navigation-compose` requires API 23), restoring installation on Android 6.0 TV hardware. The README, which previously overstated support as "Android 5.0 / API 21," has been corrected to match. Fixes [#7](https://github.com/devmesh-git/seerrtv/issues/7).
- **Removed unused `androidx.webkit` dependency** – The AndroidX WebKit compat library was declared but never imported (the in-app trailer player uses the `androidyoutubeplayer` library, and no code references `androidx.webkit`). It alone forced a minimum of API 24, so dropping it was required to reach API 23.
- **Version-safe locale lookup** – Lowering `minSdk` exposed two calls to `Configuration.getLocales()` / `LocaleList` (API 24). A new `CommonUtil.primarySystemLocale()` helper now reads the current locale safely, falling back to the deprecated `Configuration.locale` on API 23, so the app does not crash on Android 6.0.

### Unified Language Selection

- **Single source of truth (`LanguageCatalog`)** – The app-language picker, the discovery-language picker, and the first-run wizard previously each defined their own language lists using duplicate `settingsMenu_discoverLanguage*` strings that shadowed the existing `language_*` names. All three now derive their options and display names from one ordered `LanguageCatalog`, and `SUPPORTED_APP_LANGUAGES` is derived from it. The catalog must mirror the shipped `res/values-*` translation folders.
- **De-duplicated strings** – Removed the redundant `settingsMenu_discoverLanguage*` strings from every locale, added the missing `language_dutch`, and reconciled an Estonian display-name spelling that had drifted between the two former string sets.

### Full Language List for the Browse Filter

- **Live `/languages` endpoint** – The browse *Original Language* filter previously offered a small hardcoded list. `getLanguages()` now fetches the full TMDB language set from the Seerr API (`GET /api/v1/languages`), mirroring the existing `getRegions()` call, so the offered languages always match the connected server. On failure the list is simply empty (the app is backend-dependent, so no offline fallback is warranted).
- **Searchable language selector** – The language filter is now type-to-search (client-side over the loaded list) so the full ~180-language set is navigable with a remote. The shared single-select search component was generalized to support non-integer (ISO-code) item ids.
- **Removed dead code** – Deleted `FilterControls.kt`, an earlier set of filter composables that was fully superseded by `FiltersDrawer` and no longer referenced, plus the ~16 filter/rating string resources it orphaned.

### Release-Build Lint Cleanup

- `lintDirectAppRelease` now passes with **0 errors** (previously 20+). Completed the previously-partial language-name translations across every locale (`MissingTranslation`), version-guarded the API-24 locale call (see above), and added narrowly-scoped `@Suppress` annotations — with justifying comments — for genuine false positives (`LocalContextGetResourceValueCall` in non-composable string resolvers; `UnrememberedMutableState` for state that is retained in a remembered map). Removed the string resources orphaned by the dead-code deletion.

### Dependency Refresh & SDK 37

- **Toolchain / library updates** – Kotlin `2.3.21 → 2.4.0`, Hilt/Dagger `2.59.2 → 2.60`, hilt-navigation-compose `1.3.0 → 1.4.0`, Compose BOM `2026.05.00 → 2026.06.01`, Compose UI/foundation `1.11.1 → 1.11.4`, lifecycle `2.10.0 → 2.11.0`, Coil `3.4.0 → 3.5.0`, ktor `3.5.0 → 3.5.1`, core-ktx `1.18.0 → 1.19.0`. `compileSdk` / `targetSdk` raised `36 → 37`.
- **Verified against `minSdk = 23`** – Manifest merging imposes no higher minimum from any updated dependency, and Android Lint reports zero `NewApi` violations, so the refreshed dependency set still supports Android 6.0 (API 23).
- **Hilt 2.60 compile fix** – Dagger/Hilt 2.60 stopped declaring `error_prone_annotations` transitively, but its generated code still imports `@CanIgnoreReturnValue`, which broke the Hilt Java compile (`package com.google.errorprone.annotations does not exist`). Added `compileOnly(libs.errorprone.annotations)` — a compile-time-only (CLASS-retention) annotation, so it is not shipped in the APK.

### Dead-Code Cleanup & Static Analysis

- **Detekt** – Added the detekt Gradle plugin with a config scoped to dead-code rules (`config/detekt/detekt.yml`); no baseline is committed, so newly-introduced dead code fails the check. The plugin is applied **lazily** — only when a `detekt` task is requested — because detekt 1.23.8 (the latest release) calls a Gradle API deprecated on Gradle 9 at plugin-apply time; deferring it keeps normal builds (`assemble` / `test` / IDE sync) warning-free. Run it with `./gradlew detekt` (it is not wired into `check`).
- **Removed the dead code it surfaced** – ~30 unused imports across the UI layer; unused private members (`removeCustomSliderMeta`, `calculateActiveFilterCount`, `savedSelection`, `recomposeKey`, `firstVisibleIndex`, `availableSortOptions`); a dead debug-data subsystem (`createDebugData` / `updateDebugProgress` in `CommonComponents`); leftover commented-out blocks in `SeerrApiService`, `MainScreen`, and `components/MediaInfo`; three stray unused imports (`View`, `Build`, `LocaleList`); and the orphaned `mipmap-anydpi-v26/seerrtv_icon_only.xml` adaptive-icon variant.

### Consistent Language / Region Picker Scrolling

- **Fixed the un-scrollable Discovery/App language pickers** – The Settings *Discovery Language* and *Application Language* sub-menus rendered their options in a plain `Column`, so the list never scrolled: every option was crammed into the available height and the last entry (e.g. Hungarian) was squished and clipped as you navigated past the fold. Both now use a `LazyColumn` that scrolls to follow focus, matching the *Default Streaming Region* picker.
- **Single shared scroll helper** – Introduced `LazyListState.ensureItemFullyVisible(index)`, which scrolls only as far as needed to bring the focused row fully into view, correctly handling a row that is *partially* clipped at the top or bottom edge (the case the previous range-check logic missed). The *Default Streaming Region* picker and the first-run wizard's language step were switched from their own bespoke scroll heuristics to this same helper, so every language/region picker in the app now scrolls identically.

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.06 (versionCode 129); `minSdk` lowered from 25 to 23; removed unused `androidx.webkit` dependency.
- `gradle/libs.versions.toml` – Removed the now-unused `androidx-webkit` library and `webkit` version entries.
- `README.md` – Corrected the stated minimum device requirement to Android 6.0 / API 23.
- `tv/src/main/java/ca/devmesh/seerrtv/util/LanguageCatalog.kt` – **New.** Single source of truth for supported languages (code → display-name resource).
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – `getLanguages()` now calls the `/languages` API endpoint (was a static list).
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/MediaDiscoveryViewModel.kt` – Handles the `getLanguages()` `ApiResult`; added client-side `searchLanguages()` / `clearLanguageSearch()` and `languageSearchResults` state.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FiltersDrawer.kt` – Language filter switched to the searchable selector; `FilterSearchSelectionSingle` generalized to a generic id type.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FilterControls.kt` – **Deleted.** Unused, superseded by `FiltersDrawer`.
- `tv/src/main/java/ca/devmesh/seerrtv/util/CommonUtil.kt` – Added `primarySystemLocale()` (version-safe locale lookup).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsScreen.kt` / `ConfigScreen.kt` – Language pickers now derive from `LanguageCatalog`. Added the shared `LazyListState.ensureItemFullyVisible()` helper; the App/Discovery language and Default Streaming Region sub-menus and the first-run language step all use it for consistent, fully-visible focus scrolling (App/Discovery language menus converted from a non-scrolling `Column` to `LazyColumn`).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaInfoTable.kt` – Uses `CommonUtil.primarySystemLocale()`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt`, `AddCommentModal.kt`, `IssueReportModal.kt`, `components/CommonComponents.kt` – Scoped `@Suppress` lint annotations for verified false positives.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – `SUPPORTED_APP_LANGUAGES` derived from `LanguageCatalog`; added `hu`; uses `primarySystemLocale()`.
- `tv/src/main/java/ca/devmesh/seerrtv/model/UserModels.kt` – Added `SafeIntSerializer` and applied it to the `User` model's nullable integer fields.
- `tv/src/main/res/values/strings.xml` and all `values-*/strings.xml` – New Hungarian resource file (`values-hu`); added Hungarian/Dutch names and completed backfilled names; removed duplicate `settingsMenu_discoverLanguage*` and orphaned `filter_*` / `rating_*` strings.
- `tv/src/test/java/ca/devmesh/seerrtv/model/UserSerializationTest.kt` – New unit tests covering integer/null/corrupted/numeric-string quota values.
- `gradle/libs.versions.toml` – Dependency version bumps (see *Dependency Refresh*); added `errorprone-annotations` and `detekt` entries.
- `tv/build.gradle.kts` – `compileSdk`/`targetSdk` 37; lazily applies the detekt plugin (only when a `detekt` task runs) with dead-code config; added `compileOnly(libs.errorprone.annotations)`.
- `config/detekt/detekt.yml` – **New.** Detekt configuration scoped to dead-code/unused-declaration rules.
- Various `tv/src/main/java/.../ui/**` files – Removed unused imports and dead private members/functions flagged by detekt.
- `tv/src/main/res/mipmap-anydpi-v26/seerrtv_icon_only.xml` – **Deleted.** Unreferenced adaptive-icon variant.

---

## 0.28.05

### Browse / genre filters (parity with Seerr web)

- **Full TMDB genre lists** – The Movies/Series filters drawer loads genres from `genres/movie` and `genres/tv` instead of the paginated `discover/genreslider/*` path (which only ever surfaced the first client-side page of genres). Users now see every official TMDB genre, alphabetically sorted, aligned with how the Seerr web browse filters work.
- **Home carousel unchanged** – The main-screen Movie/Series genre rows still use `discover/genreslider/*` so backdrop artwork remains unchanged.
- **`GenreResponse.backdrops`** – Defaults to an empty list so the same model deserializes both endpoints (`genres/*` omits backdrops).
- **Clear API naming** – Carousel helpers renamed to `getMovieGenreSlider` / `getTVGenreSlider`; filter loaders renamed to `getMovieGenresForFilters` / `getTVGenresForFilters`. Credits to [@leceuv](https://github.com/leceuv) for the filter endpoint fix ([#6](https://github.com/devmesh-git/seerrtv/pull/6)).

### User profiles / remote avatars

- **`UserProfile.remoteAvatarUrl`** – Persists the resolved avatar URL from Seerr `/auth/me` when the backend supplies Plex thumbs or root-relative paths (`/avatarproxy/...`, Jellyfin/Emby).
- **`AvatarUrlResolver`** – Normalizes avatar strings to absolute HTTPS URLs against the configured Seerr origin (handles absolute URLs, protocol-relative `//`, and leading `/`).
- **`ProfileAvatar` composable** – Circular avatar with Coil loading over initials fallback; logs failures and falls back cleanly when the image cannot load.
- **Authenticated profile images** – Shared Coil `ImageLoader` attaches `SeerrImageAuthInterceptor`, which applies existing session/API-key cookies and CSRF headers to requests targeting the Seerr host (`authenticateImageRequestIfNeeded` in `SeerrApiService`).
- **UI wiring** – Top bar, settings header, profile selection, and profile management screens use `ProfileAvatar` with persisted remote URLs.

### Build toolchains & dependencies

- **`tv/build.gradle.kts`** – Version 0.28.05 (versionCode 128).
- **Android Gradle Plugin** – 9.2.1.
- **Kotlin** – 2.3.21; **KSP** – 2.3.2.
- **Compose BOM** – 2026.05.00 (Compose UI/Foundation 1.11.1 per BOM pins).
- **Other bumps** – Ktor 3.5.0; Coil 3.4.0; assorted AndroidX lifecycle/navigation versions aligned with the catalog.
- **Gradle wrapper** – 9.4.1.

### CI

- **Discord notifications** – Workflow also reacts to GitHub **release** events (published) and tag pushes (in addition to existing triggers).

### Files Modified

- `.github/workflows/discord-notifications.yml` – Release/tag Discord notification steps.
- `gradle/libs.versions.toml` – AGP, Kotlin, Compose BOM, Ktor, Coil, and related dependency bumps.
- `gradle/wrapper/gradle-wrapper.properties` – Gradle 9.4.1.
- `tv/build.gradle.kts` – Version 0.28.05 (versionCode 128).
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – Coil `ImageLoader` adds `SeerrImageAuthInterceptor`.
- `tv/src/main/java/ca/devmesh/seerrtv/di/AppModule.kt` – Registers `SeerrImageAuthHolder.apiService` for image auth.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Genre slider vs filter endpoints; `authenticateImageRequestIfNeeded`; optional `GenreResponse.backdrops`.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrImageAuthHolder.kt` – **New** — holder for image-auth delegation.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrImageAuthInterceptor.kt` – **New** — OkHttp interceptor for Seerr-hosted images.
- `tv/src/main/java/ca/devmesh/seerrtv/model/UserProfile.kt` – `remoteAvatarUrl` field.
- `tv/src/main/java/ca/devmesh/seerrtv/model/UserModels.kt` – **Removed** (unused types consolidated elsewhere).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/ProfileAvatar.kt` – **New** — remote avatar + initials UI.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MainTopBar.kt` – Uses `ProfileAvatar`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsScreen.kt` – Uses `ProfileAvatar`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/UserProfileSelectionScreen.kt` – Uses `ProfileAvatar`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/UserProfilesManagementScreen.kt` – Uses `ProfileAvatar`.
- `tv/src/main/java/ca/devmesh/seerrtv/util/AvatarUrlResolver.kt` – **New** — Seerr avatar URL resolution.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Persist/restore `remoteAvatarUrl` on profiles.
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/MediaDiscoveryViewModel.kt` – `loadGenres` uses filter genre endpoints + sort.
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/SeerrViewModel.kt` – Calls renamed genre slider methods.

---

## 0.28.04

### Estonian (ET) Language Support

- **Full UI Localization** – Added comprehensive Estonian translations for the entire application interface (over 500 strings).
- **Settings Integration** – Estonian is now selectable as both an Application Language and a Discovery Language in the settings menu.
- **UI Optimization** – Tailored the length of Estonian translations specifically for TV screens to ensure critical labels and descriptions fit without clipping or overlapping.
- **Supported Languages** – Registered the Estonian locale (`et`) in the core language management system to ensure persistence across sessions.

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.04 (versionCode 127).
- `tv/src/main/res/values/strings.xml` – Added Estonian language name and setting keys.
- `tv/src/main/res/values-et/strings.xml` – New Estonian localization resource file.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsScreen.kt` – Registered Estonian in the UI selection menus.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Added `et` to `SUPPORTED_APP_LANGUAGES`.

---

## 0.28.03

### Seerr CSRF & session cookies

#### API client
- **Set-Cookie handling** – Parses `connect.sid`, `_csrf`, and `XSRF-TOKEN` from Seerr responses and merges them into session state (or API-key CSRF state when using `X-Api-Key` without a browser session).
- **Request headers** – Session-based auth sends `Cookie` with `connect.sid` and optional `_csrf`; unsafe methods (`POST` / `PUT` / `PATCH` / `DELETE`) also send `X-XSRF-TOKEN` when available. API-key mode can send `_csrf` / `X-XSRF-TOKEN` the same way when the server enables CSRF protection.
- **403 vs re-login** – A 403 whose body indicates an invalid CSRF token is no longer treated as a generic authentication failure (avoids wiping a valid session on transient CSRF mismatch).
- **POST `Content-Type`** – `application/json` is set only for `POST` requests that include a body (avoids incorrect headers on empty POSTs).
- **Config updates** – API-key CSRF cookies are cleared whenever config changes. Session and cached user info are cleared only when host, auth type, credentials, or Cloudflare client settings actually change (`isSameSeerrConnection`), so harmless config refreshes do not force a full re-login.
- **`PaginatedResponse` JSON** – `total_pages` / `total_results` are deserialized via `@SerialName` into `totalPages` / `totalResults` so snake_case API fields map correctly to Kotlin properties.

### TV requests & TVDB id

#### Models & request flow
- **`ExternalIds`** – Added optional `tvdbId` (from the details endpoint) so TV shows can be requested when `mediaInfo.tvdbId` is missing but TMDB/external ids expose TVDB.
- **Request modal & default request** – TV lookup requirement and submitted `tvdbId` prefer explicit lookup selection, then `mediaInfo.tvdbId`, then `externalIds.tvdbId`. Added debug logging for the resolved source.

### Direct-release APK naming & updates

#### Build & GitHub releases
- **Launcher asset name** – Direct-release launcher APKs are renamed to `SeerrTV-vX.Y.Z.launcher.apk` (dot before `launcher`) so GitHub’s default name sort lists the main app APK first; legacy `SeerrTV-vX.Y.Z-launcher.apk` remains supported.
- **In-app updater** – `UpdateManager` treats both naming patterns as launcher assets and excludes them from the main-app “first `.apk`” fallback.

### Docs & UX

- **README** – Documented the new launcher filename; bug-report FAQ now points to [Support Logs Guide](docs/HOWTO_SupportLogs.md).
- **Issue report modal** – Warning when Seerr internal media id is missing is logged only when the issue modal is shown, with a clearer message.

### Profile selection carousel

- **Scroll & center** – The startup profile picker’s horizontal list uses `LazyListState` with side padding and animated scrolling so the focused profile stays centered and no longer moves off-screen when navigating with the d-pad (touch scrolling disabled on the row).
- **Layout** – Profile column width and inter-item spacing are tightened so avatars sit closer together (wide columns were adding empty space between circles, not just `spacedBy`).

### Dependencies

- **Version catalog** (`gradle/libs.versions.toml`) – Kotlin 2.3.20; Compose BOM 2026.03.01; Compose Foundation/UI 1.10.6; Ktor 3.4.2.
- **Ktor** – Removed unused `ktor-client-android` and `ktor-client-cio` library entries from the catalog (the app uses the OkHttp client only).

### Files Modified

- `gradle/libs.versions.toml` – Dependency version bumps and unused Ktor catalog cleanup.
- `tv/build.gradle.kts` – Version 0.28.03 (versionCode 126); direct-release APK rename to `.launcher.apk`.
- `README.md` – Launcher APK naming; support logs link in FAQ.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – CSRF/session cookies, auth headers, config/session clearing, POST content-type guard; `PaginatedResponse` `@SerialName` mapping; refresh retry `raw = false`; `X-XSRF-TOKEN` cleanup; custom-slider discover typing cleanup.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/UserProfileSelectionScreen.kt` – Centered carousel scroll, tighter profile slot width/spacing, d-pad-only row scrolling.
- `tv/src/main/java/ca/devmesh/seerrtv/model/CommonModels.kt` – `ExternalIds.tvdbId`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` – Issue modal logging.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/RequestModal.kt` – TVDB resolution from `externalIds`.
- `tv/src/main/java/ca/devmesh/seerrtv/util/UpdateManager.kt` – Launcher asset name compatibility.
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/RequestViewModel.kt` – Default TV request `tvdbId` from `externalIds`.

---

## 0.28.02

### Media details & routing

#### Fix movie/TV details failing with HTTP 500 (`/movie/0`)
- **Root cause** – v0.28.01 navigation used `tmdbId` ahead of `id` for the details route. Many discover responses include `tmdbId: 0` as a sentinel while `id` holds the real TMDB id; Kotlin’s `tmdbId ?: id` still chose `0`, so the app called `/api/v1/movie/0` and the server returned “Unable to retrieve movie.”
- **Main screen** – Restored opening media details with `Media.id` (same behavior as v0.27.03). Watchlist rows are still normalized in `SeerrApiService` so `id` matches the TMDB id before items appear in carousels.
- **Watchlist poster enrichment** – Only align `id` from `tmdbId` when `tmdbId > 0` (never copy `0`). When fetching poster/backdrop, resolve the TMDB key the same way so enrichment does not hit `movie/0` or `tv/0`.
- **Removed** – The `idForDetailsRoute` / `effectiveIdForTmdbApi` helpers on `Media` (no longer needed for navigation).

### Files Modified

- `tv/build.gradle.kts` – Version 0.28.02 (versionCode 125).
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Watchlist enrichment guards and TMDB key resolution.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt` – Details navigation uses `id` again.
- `tv/src/main/java/ca/devmesh/seerrtv/model/MainScreenModels.kt` – Dropped routing helper extensions.

---

## 0.28.01

### Multi-user Profiles

#### Profile-centric configuration
- Added persistent `UserProfile` support (1:M profiles), each embedding an API configuration.
- Migrated legacy single-config setups into a default profile and ensured the active profile is always valid.
- Added `ProfileSettings` to `UserProfile` so app language, discovery language, streaming region, folder selection, clock format, and trailer-webview preference are stored per profile.
- Updated `SharedPreferencesUtil` getters/setters to read/write active profile settings first, with fallback for legacy global keys.
- Added migration logic to move legacy global setting keys into profile storage and clean up old keys after migration.
- Added pending-language persistence for new profile creation flow so language selection can be staged before profile save.

#### Profile selection, management & PIN protection
- Added `UserProfileSelectionScreen` at startup when multiple profiles exist (or when the single profile is PIN protected).
- Profile avatars use two-letter initials derived from username/email with uniqueness enforced across profiles.
- Optional numeric PIN protection is supported locally (hash + verify) before activating a profile.
- Added `UserProfilesManagementScreen` and a `User profiles` Settings entry to manage profiles (add/configure avatar+PIN/delete) with active-profile-only enforcement.
- Reused backend user info (e.g., request/quota values) via existing `/auth/me` calls to display profile-specific usage in the management UI.
- Synced active profile display name/initials from `/auth/me` data after login.

### Top Bar, DPAD & Startup Flow
- Updated top bar to show the active profile avatar and to route avatar selection to the profile selector.
- Extended DPAD/focus handling to include avatar focus, profile selection/management routes, and a dedicated details `WATCHLIST_ACTION` focus target.
- Refined startup/profile-selection handling so config/auth is correctly gated by profile activation.
- Ensured profile switching re-authenticates with the active profile config, applies one-time selection-skip behavior, and recreates activity where needed so per-profile settings are applied immediately.

### Watchlist Actions in Details
- Added a dedicated Watchlist action button in media details for Jellyfin/Emby profiles (`Add to Watchlist` / `Remove from Watchlist`).
- Added optimistic watchlist membership tracking in `SeerrViewModel` with rollback on API error and refresh from watchlist discovery pages.
- Added explicit watchlist APIs in `SeerrApiService` (`addToWatchlist`, `removeFromWatchlist`, `getWatchlistMembershipItems`) including compatibility fallback when DELETE query parameters are rejected by some OpenAPI setups.
- Updated discover/watchlist requests to avoid unsupported `language` query usage for that endpoint.
- Improved watchlist/discovery media normalization by preferring TMDB id for stable routing and carousel state updates.

### Data & Localization
- Scoped genre caches by discovery language so movie/TV genre metadata refreshes correctly when language changes.
- Updated splash messages to show media server detection type (`Plex`, `Jellyfin`, `Emby`) or explicit "not configured" status.
- Added localized strings for watchlist actions/messages, profile settings menu label, and splash media-server detection state.
- Added/updated translations across `values`, `values-de`, `values-es`, `values-fr`, `values-ja`, `values-nl`, `values-pt`, and `values-zh`.

### Files Modified
- `tv/build.gradle.kts` – Version bump to 0.28.01 (versionCode 122).
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/model/MainScreenModels.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/model/UserProfile.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/ConfigScreen.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaBrowseScreen.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/UserProfileSelectionScreen.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/UserProfilesManagementScreen.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MainTopBar.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/ActionButtons.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/EnhancedMediaCarousel.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaDetailsActionButtons.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/TopBarController.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsScreen.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/focus/AppFocusManager.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/ui/state/FocusArea.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt`
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/SeerrViewModel.kt`
- `tv/src/main/res/values/strings.xml`
- `tv/src/main/res/values-de/strings.xml`
- `tv/src/main/res/values-es/strings.xml`
- `tv/src/main/res/values-fr/strings.xml`
- `tv/src/main/res/values-ja/strings.xml`
- `tv/src/main/res/values-nl/strings.xml`
- `tv/src/main/res/values-pt/strings.xml`
- `tv/src/main/res/values-zh/strings.xml`

---
## 0.27.03

### Stability & ANRs

#### Coil image cache (request / home refresh)
- **No main-thread disk eviction** – Clearing the Coil disk cache after a successful media request or during the home “recent requests” refresh no longer runs on the UI thread. Disk deletes can block for a long time on TV/storage and were implicated in production ANRs (`DiskLruCache` / `File.delete` on `main`).
- **Shared loader + async clear** – `RefreshManager` schedules cache clear via `SeerrTV.clearImageCachesAsync()` on a background dispatcher. `MainScreen` uses `withContext(Dispatchers.IO)` for the same operation with the composable’s `ImageLoader`.
- **Lazy `ImageLoader`** – `SeerrTV` builds `ImageLoader` (and its OkHttp stack) on first use instead of in `Application.onCreate()`, reducing work during app bind.

#### Compose text layout (emoji / long server strings)
- **Bounded dynamic text** – Issue comments, creator display names, person aliases, biography (expanded), and media overviews (including “full” mode) are capped and use `maxLines` + `TextOverflow.Ellipsis` where appropriate to avoid long main-thread passes through `EmojiProcessor` / paragraph layout.
- **`uiTruncateForDisplay()`** – New helper in `tv/src/main/java/ca/devmesh/seerrtv/util/UiText.kt` for consistent display truncation of API/user-provided strings.

#### Media details (title wrapping)
- **Long titles next to the info panel** – The overview title uses `Row` + `Modifier.weight(1f)` and `widthIn(min = 0)` so the headline measures against the real width of the middle column. Previously, intrinsic single-line width (especially for titles exactly at the “short” length threshold) fought the weighted `Row`/`Column` layout and could collapse to a one-character-wide strip beside the ratings table.
- **Flex columns** – `MediaDetailsContentLayout` gives the overview and info-table columns `widthIn(min = 0)` and `fillMaxWidth()` on the content row so weighted children can shrink and wrap correctly.

#### Startup / class loading
- **Lazy Ktor `HttpClient`** – `SeerrApiService` creates its `HttpClient` on first use (thread-safe) instead of at construction time; `refreshClient()` still replaces the client under the same lock.
- **Smaller dependency surface** – Removed unused `ktor-client-android` and `ktor-client-cio` artifacts (OkHttp engine only), reducing dex/class-load pressure during cold start.

### Build & Versioning

- **Version bump** – Bumped to version 0.27.03 (versionCode 123).

### Files Modified

- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – `SeerrTV`: lazy `ImageLoader`, `clearImageCachesAsync()`, `applicationScope`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/RefreshManager.kt` – Async cache clear via application context.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt` – IO dispatcher for cache clear during recent-requests refresh.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/IssueDetailsModal.kt` – Truncation, `remember`, `maxLines` / ellipsis for creator and comments.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/PersonScreen.kt` – Name / aliases / biography bounds.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaInfo.kt` – Overview cap in full mode; `maxLines` / ellipsis; title row `weight` / `widthIn(min = 0)` for proper wrapping.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaDetailsContentLayout.kt` – `fillMaxWidth()` on content row; `widthIn(min = 0)` on weighted overview/info columns.
- `tv/src/main/java/ca/devmesh/seerrtv/util/UiText.kt` – New `uiTruncateForDisplay()` helper.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Lazy, synchronized `HttpClient` lifecycle.
- `tv/build.gradle.kts` – Version 0.27.03 (versionCode 123); removed extra Ktor client engines.

---

## 0.27.02

### Home Screen & Focus

#### Category row selection consistency
- **Per-category selected indices** – `ScrollableCategoriesSection` now keeps a stable map of selected carousel indices per `MediaCategory`, keyed to the current discover row set.
- **Dynamic rows** – When server-driven categories load or reorder, indices are created for new categories and pruned for removed ones so selection state stays aligned with visible rows.
- **Highlight sync** – `CarouselSection` receives the per-category state so the focused item highlight does not desynchronize from the active category during first load or when row content changes.
- **Top bar** – Entering the top bar still clears per-category selections (`-1`) so focus transitions remain consistent.

### Build & Versioning

- **Version bump** – Bumped to version 0.27.02 (versionCode 122).

### Files Modified

- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt` – `ScrollableCategoriesSection`: per-category `selectedMediaIndices` state map, `LaunchedEffect` sync with `categories` / `selectedCategory` / `selectedMediaIndex`, wiring into `CarouselSection`.
- `tv/build.gradle.kts` – Version 0.27.02 (versionCode 122).

---

## 0.27.03

### Stability & ANRs

#### Coil image cache (request / home refresh)
- **No main-thread disk eviction** – Clearing the Coil disk cache after a successful media request or during the home “recent requests” refresh no longer runs on the UI thread. Disk deletes can block for a long time on TV/storage and were implicated in production ANRs (`DiskLruCache` / `File.delete` on `main`).
- **Shared loader + async clear** – `RefreshManager` schedules cache clear via `SeerrTV.clearImageCachesAsync()` on a background dispatcher. `MainScreen` uses `withContext(Dispatchers.IO)` for the same operation with the composable’s `ImageLoader`.
- **Lazy `ImageLoader`** – `SeerrTV` builds `ImageLoader` (and its OkHttp stack) on first use instead of in `Application.onCreate()`, reducing work during app bind.

#### Compose text layout (emoji / long server strings)
- **Bounded dynamic text** – Issue comments, creator display names, person aliases, biography (expanded), and media overviews (including “full” mode) are capped and use `maxLines` + `TextOverflow.Ellipsis` where appropriate to avoid long main-thread passes through `EmojiProcessor` / paragraph layout.
- **`uiTruncateForDisplay()`** – New helper in `tv/src/main/java/ca/devmesh/seerrtv/util/UiText.kt` for consistent display truncation of API/user-provided strings.

#### Media details (title wrapping)
- **Long titles next to the info panel** – The overview title uses `Row` + `Modifier.weight(1f)` and `widthIn(min = 0)` so the headline measures against the real width of the middle column. Previously, intrinsic single-line width (especially for titles exactly at the “short” length threshold) fought the weighted `Row`/`Column` layout and could collapse to a one-character-wide strip beside the ratings table.
- **Flex columns** – `MediaDetailsContentLayout` gives the overview and info-table columns `widthIn(min = 0)` and `fillMaxWidth()` on the content row so weighted children can shrink and wrap correctly.

#### Startup / class loading
- **Lazy Ktor `HttpClient`** – `SeerrApiService` creates its `HttpClient` on first use (thread-safe) instead of at construction time; `refreshClient()` still replaces the client under the same lock.
- **Smaller dependency surface** – Removed unused `ktor-client-android` and `ktor-client-cio` artifacts (OkHttp engine only), reducing dex/class-load pressure during cold start.

### Build & Versioning

- **Version bump** – Bumped to version 0.27.03 (versionCode 123).

### Files Modified

- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – `SeerrTV`: lazy `ImageLoader`, `clearImageCachesAsync()`, `applicationScope`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/RefreshManager.kt` – Async cache clear via application context.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt` – IO dispatcher for cache clear during recent-requests refresh.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/IssueDetailsModal.kt` – Truncation, `remember`, `maxLines` / ellipsis for creator and comments.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/PersonScreen.kt` – Name / aliases / biography bounds.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaInfo.kt` – Overview cap in full mode; `maxLines` / ellipsis; title row `weight` / `widthIn(min = 0)` for proper wrapping.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaDetailsContentLayout.kt` – `fillMaxWidth()` on content row; `widthIn(min = 0)` on weighted overview/info columns.
- `tv/src/main/java/ca/devmesh/seerrtv/util/UiText.kt` – New `uiTruncateForDisplay()` helper.
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Lazy, synchronized `HttpClient` lifecycle.
- `tv/build.gradle.kts` – Version 0.27.03 (versionCode 123); removed extra Ktor client engines.

---

## 0.27.02

### Home Screen & Focus

#### Category row selection consistency
- **Per-category selected indices** – `ScrollableCategoriesSection` now keeps a stable map of selected carousel indices per `MediaCategory`, keyed to the current discover row set.
- **Dynamic rows** – When server-driven categories load or reorder, indices are created for new categories and pruned for removed ones so selection state stays aligned with visible rows.
- **Highlight sync** – `CarouselSection` receives the per-category state so the focused item highlight does not desynchronize from the active category during first load or when row content changes.
- **Top bar** – Entering the top bar still clears per-category selections (`-1`) so focus transitions remain consistent.

### Build & Versioning

- **Version bump** – Bumped to version 0.27.02 (versionCode 122).

### Files Modified

- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt` – `ScrollableCategoriesSection`: per-category `selectedMediaIndices` state map, `LaunchedEffect` sync with `categories` / `selectedCategory` / `selectedMediaIndex`, wiring into `CarouselSection`.
- `tv/build.gradle.kts` – Version 0.27.02 (versionCode 122).

---

## 0.27.01

### Discover & Home Screen

#### Server-driven discover categories (new)
- **API as source of truth** – Discover rows (order, visibility, custom sliders) are now fully driven by `GET /api/v1/settings/discover`. The Seerr server’s discover settings define what appears on the home screen for all users.
- **How it works** – The app fetches discover sliders from the API, sorted by `order` and filtered by `enabled`. Built-in categories (Recently Added, Trending, Popular Movies, etc.) and custom sliders configured on the server are shown in one unified list. No local overrides—what the server admin configures is what users see.
- **Custom sliders** – Server-defined custom sliders are supported; titles are cached locally so labels resolve offline. Refresh updates both the slider list and content from the server.

### Developer tools

#### String resource checker
- **`scripts/check_string_refs.py`** – New script to detect orphaned strings (defined but unused) and undefined strings (referenced but not in `strings.xml`). Run with `--orphaned` or `--undefined` for a specific check, or no args for both.

### Build & Versioning

- **Version bump** – Bumped to version 0.27.01 (versionCode 121).
- **Gradle task robustness** – Relaxed `printBuildOutputs` inputs so the task no longer fails when `outputs/bundle` is absent (e.g., direct APK-only builds); it now only declares APK outputs as required and treats AABs as optional.

### Files Modified
- `tv/build.gradle.kts` – Version 0.27.01 (versionCode 121); `printBuildOutputs` task no longer declares `outputs/bundle` as a required input directory.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsScreen.kt` – Simplified settings menu; consolidated on server-driven discover.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Removed local discover order/enabled helpers; kept custom slider metadata caching.
- `tv/src/main/res/values/strings.xml` and `values-*/strings.xml` – Removed orphaned string resources.
- `scripts/check_string_refs.py` – New script for string reference validation.

---

## 0.26.17

### Settings Screen & Navigation

#### Full-screen Settings Screen
- **Dedicated `settings` route** – Settings is now a full-screen composable (`SettingsScreen`) instead of an overlay menu, with its own navigation destination and fade transitions.
- **Two-panel layout** – Settings uses a left-hand menu list with auto-scrolling and a right-hand detail panel that shows contextual descriptions, hints, and summaries for each setting.
- **Improved About section** – The About view now presents a richer layout with localized copy for the original author, community links, and a short community-driven project description.
- **Update check UX** – On direct builds, the "Check for Update" row now shows a dedicated detail panel on the right and uses a localized "No update available" toast when no newer version is found.

#### Focus & DPAD Integration
- **Settings focus state** – Added a `SettingsScreen` entry to `AppFocusState` so the global focus manager can treat Settings as its own screen.
- **DPAD config for Settings** – Introduced `createSettingsScreenDpadConfig` so Back is handled through `DpadController` (consuming KeyUp) while directional/Enter remain native Compose focus, avoiding double-Back issues.
- **Main screen restore behavior** – `NavigationCoordinator` and `MainScreen` now treat returns from Settings like returns from Details/Discovery (`settings_to_main` entry type), restoring scroll/focus without re-running initial focus logic and briefly debouncing Back to avoid accidental exits.

### Authentication & Error Handling

#### Auth Error Flow
- **Explicit `handleAuthenticationError`** – Replaced the generic `handleConnectionError(isAuthenticationError = true)` with a dedicated `handleAuthenticationError()` helper so all auth failures consistently set `isAuthError = true` and show the connection error dialog.
- **Update validation flow** – Authentication, Cloudflare, and base-connection failures during configuration validation now all route through the unified auth error handler, improving consistency across error paths.

### Build & Versioning

#### Version Code Source of Truth
- **Centralized version code** – Introduced `appVersionCode` alongside `appVersionName` in `tv/build.gradle.kts`, wiring `defaultConfig.versionCode` to this constant for a single, explicit source of truth.
- **Version bump** – Bumped to version 0.26.17 (versionCode 120).

### Documentation

#### README
- **Community site URL** – Normalized the Seerr community website link to `https://seerr.dev` (without trailing slash) for consistency with other references.

### Files Modified
- `tv/build.gradle.kts` – Added `appVersionCode` constant; wired `versionCode` to it; version bumped to 0.26.17 (versionCode 120).
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – Switched from `SettingsMenu` overlay to `SettingsScreen` route; added `settings` destination; introduced `handleAuthenticationError`; simplified delay call; adjusted top bar focus callback to ignore booleans.
- `tv/src/main/java/ca/devmesh/seerrtv/navigation/NavigationCoordinator.kt` – Made `navController` a property; enhanced debug logging; added `settings_to_main` entry type and back debounce when returning from Settings.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt` – Treated `settings_to_main` like other return types when restoring scroll/focus; expanded initial-focus LaunchedEffect guard to skip when coming back from Settings/Details; added debug logging.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` → `SettingsScreen.kt` – Renamed and refactored into full-screen Settings route with left/right panels, localized detail descriptions, improved About layout, DPAD integration, and updated update-check behavior and dialog lifecycle.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/focus/AppFocusManager.kt` – Added `AppFocusState.SettingsScreen` and `toString` support.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/focus/DpadController.kt` – Mapped `SettingsScreen` to an appropriate DPAD section for focus routing.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/focus/ScreenDpadConfigs.kt` – Added `createSettingsScreenDpadConfig` and routed `"settings"` through it in `getDpadConfigForRoute`.
- `tv/src/main/res/values/strings.xml` and `values-*/strings.xml` – Added localized Settings descriptions, update-check texts, "no update" toast message, right-panel placeholder, and About copy (including `https://seerr.dev`); reused new strings inside `SettingsScreen`.
- `README.md` – Updated Seerr community website URL to `https://seerr.dev`.

---

## 0.26.16

### Direct Distribution & Updates

#### Update check (direct flavor)
- **Correct APK per flavor** – The in-app update check now selects the right asset from GitHub Releases: the main app looks for `SeerrTV-vX.Y.Z.apk` and the launcher build looks for `SeerrTV-vX.Y.Z-launcher.apk`, so each flavor is offered only its own update.
- **Fallbacks** – If release assets use the legacy single-APK layout, the app still finds the appropriate file (first non-launcher `.apk` for main app, first `-launcher.apk` for launcher).

#### Build & Gradle
- **Single entry points for direct** – `assembleDirectRelease` and `assembleDirectDebug` each build both the main app and launcher APKs in one run (no need to run two tasks).
- **Custom APK naming** – Direct release APKs are renamed after build to `SeerrTV-vX.Y.Z.apk` and `SeerrTV-vX.Y.Z-launcher.apk` for consistent uploads to GitHub Releases.
- **Play build disambiguation** – `bundlePlayRelease` and `bundlePlayDebug` are defined so they build the main Play Store app (playApp); use `bundlePlayAppRelease` / `bundlePlayLauncherRelease` etc. when you need a specific variant.
- **Configuration-cache safe** – `printBuildOutputs` uses only serializable task inputs (no `Project` capture), so the build works with the configuration cache enabled.
- **Simplified finalizers** – Output paths are printed only after the four main tasks (`assembleDirectDebug`, `assembleDirectRelease`, `bundlePlayDebug`, `bundlePlayRelease`). The generic `assembleDebug` is no longer a primary target.

### Navigation & Focus

#### Filters Drawer
- **Active filter count** – The drawer now derives the active filter count directly from `filters.activeCount()` instead of syncing via state and `LaunchedEffect`, so the "Filters (N)" label and clear/indicator stay in sync with the current filter state.
- **Back handling** – Back from a sub-screen and Back from Categories are handled with a shared action; a short guard prevents dismissing the drawer when Back was used to return from a sub-screen (avoids double-handling), and back presses are debounced to avoid double delivery on fast devices (e.g. Shield).

#### Top Bar
- **Search screen focus** – On the search route the Top Bar remaps Search to Settings only when the current Top Bar focus is actually Search, so the user can move to Settings/Series/Movies and no longer gets stuck with focus repeatedly reset to Settings.
- **Back in Top Bar** – Back while focus is in the Top Bar now returns focus to the underlying screen (main, details, search, discovery, browse, person) instead of being consumed with no effect, fixing users getting stuck (e.g. on the search screen).

### Documentation

#### README
- **Build tasks table** – Added a single table listing the four main build tasks (Play debug/release, Direct debug/release) and their outputs.
- **Unified build sections** – Play and Direct distribution sections shortened to one code block each; platform notes condensed.
- **Launcher section** – Simplified to stress `assembleDirectRelease` for both direct APKs and list launcher-only tasks only when needed.
- **Build variants** – Table updated to reference task names (`bundlePlayRelease`, `assembleDirectRelease`) and note that direct debug also produces both app and launcher APKs.
- **Release workflow** – Release steps under signing reduced to one paragraph.

### Files Modified
- `tv/build.gradle.kts` – Version 0.26.16 (versionCode 119); `appVersionName`; rename tasks for direct release APKs; `assembleDirectDebug` / `assembleDirectRelease` / `bundlePlayDebug` / `bundlePlayRelease` entry points; `printBuildOutputs` configuration-cache safe and finalizer list updated.
- `tv/src/main/java/ca/devmesh/seerrtv/util/UpdateManager.kt` – APK asset selection by `IS_LAUNCHER_BUILD` and `SeerrTV-v*` / `-launcher.apk` naming with fallbacks.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FiltersDrawer.kt` – Active filter count derived from filters; shared Back action with sub-screen guard and debounce.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/TopBarController.kt` – Search-screen focus remap only when Top Bar focus is Search; Back in Top Bar returns focus to underlying screen.
- `README.md` – Build tasks table, consolidated Play/Direct/Launcher sections, build variants and release workflow updates.

---

## 0.26.15

### Bug Fixes

#### Configuration & API URL Handling
- **Fixed crash on invalid server URL** – Prevented `IllegalArgumentException` from OkHttp (`HttpUrl$Builder.host`) when the server hostname was empty, contained spaces, or was otherwise malformed (e.g. from browser-based config or stored bad data). Validation now runs before any network call or config save and returns a clear error to the user instead of crashing.
- **URL sanitization** – Server host input is now cleaned before validation and use: leading/trailing and internal whitespace are collapsed (e.g. `exa mple.com` → `example.com`), pasted full URLs have protocol and path stripped, and protocol is normalized to `http` or `https`. Sanitized values are used for API requests and persisted, so both manual and browser config flows store clean hostname and protocol.

### Technical Improvements

#### Code Quality
- **OkHttp URL parsing** – Replaced deprecated `HttpUrl.parse(url)` with the Kotlin extension `url.toHttpUrlOrNull()` to align with current OkHttp API and avoid deprecation warnings.

### Files Modified
- `tv/build.gradle.kts` – Version bumped to 0.26.15 (versionCode 118).
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Added `sanitizeConfigForApi`, `validateBaseUrl`; `buildApiUrl` uses sanitized host/protocol; switched to `toHttpUrlOrNull()`.
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/ConfigViewModel.kt` – Sanitize config before validation and use sanitized config for `updateConfig` and `saveConfig`.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Added `sanitizeHostnameForApi` and `sanitizeProtocolForApi`.

---

## 0.26.14

### Navigation & Focus

#### Media Browse Screen & Coordinator
- **Improved DPAD route handling** – Updated `NavigationCoordinator` to track logical DPAD routes separately from the underlying navigation back stack, reducing focus glitches when moving between main, browse, and details screens.
- **More reliable position restore** – Simplified `MediaBrowseScreen` position restoration so grid position is only restored when returning from details, avoiding unexpected jumps while browsing.
- **Initial focus behavior refined** – Adjusted initial focus so first entry to Media Browse focuses the grid (first item) instead of the search box, preventing the on-screen keyboard from popping up immediately.
- **Back navigation polish** – Refined back handling between `MediaBrowseScreen` and `FiltersDrawer` so Back now consistently closes the drawer from its main Categories screen and otherwise returns focus to the sort menu, keeping navigation predictable.
- **DPAD controller lifecycle** – Ensured browse screens unregister from the DPAD controller when disposed to avoid stale focus registrations and potential memory leaks.

#### GitHub Issues
- **Navigation & focus fixes** – Resolves GitHub issues [#1](https://github.com/devmesh-git/seerrtv/issues/1), [#2](https://github.com/devmesh-git/seerrtv/issues/2), [#3](https://github.com/devmesh-git/seerrtv/issues/3), and [#4](https://github.com/devmesh-git/seerrtv/issues/4) related to Media Browse initial focus, position restore, back handling, and DPAD route tracking.

### Build & Tooling

#### Gradle & Toolchain
- **Toolchain resolver integration** – Added the Foojay toolchain resolver plugin in `settings.gradle.kts` and a `gradle-daemon-jvm.properties` file to centralize JVM toolchain URLs across platforms.
- **Gradle/AGP upgrades** – Updated Android Gradle Plugin to 9.1.0 and bumped the Gradle wrapper to 9.3.1 for better performance and compatibility with current tooling.

#### Dependency Updates
- **Coil (compose / okhttp)**: 3.3.0 → 3.4.0
- **Hilt Android / Compiler**: 2.59.1 → 2.59.2
- **AndroidX Core KTX**: 1.17.0 → 1.18.0
- **Compose BOM**: 2026.01.01 → 2026.03.00
- **Compose Foundation / UI**: 1.10.2 → 1.10.5
- **Compose TV Foundation**: 1.0.0-alpha12 → 1.0.0-beta01
- **Activity Compose**: 1.12.3 → 1.13.0
- **Ktor**: 3.4.0 → 3.4.1

### Files Modified
- `tv/build.gradle.kts` – Version bumped to 0.26.14 (versionCode 117).
- `settings.gradle.kts` – Added Foojay toolchain resolver plugin.
- `gradle/gradle-daemon-jvm.properties` – New JVM toolchain configuration file.
- `gradle/libs.versions.toml` – Dependency version bumps (AGP, Coil, Hilt, AndroidX, Compose, Ktor).
- `tv/src/main/java/ca/devmesh/seerrtv/navigation/NavigationCoordinator.kt` – DPAD route tracking and navigation logging improvements.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaBrowseScreen.kt` – Position restore, initial focus, and back navigation refinements.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FiltersDrawer.kt` – Back handling updates for drawer close behavior.

---

## 0.26.13

### App Store Compliance

#### Android TV App Bundle
- **Resolved App Bundle Rejection** – Removed `<uses-feature android:name="android.hardware.type.television" />` from the manifest. This declaration was causing "App installation issues" on Google Play by restricting device compatibility too strictly.
- **Target SDK Validation** – Verified and maintained `targetSdk = 36` for Android 16 support.

### Technical Improvements

#### Code Quality (Compiler Warnings)
- **Resolved Kotlin Compiler Warnings** – Cleaned up various warnings to improve build stability and code cleanliness:
    - **Redundant Branches** – Removed redundant `else` branches in `when` statements across `MediaDiscoveryScreen.kt`, `MediaCard.kt`, and `SeerrViewModel.kt`.
    - **Unnecessary Safe Calls** – Removed unnecessary `?.` safe calls on non-null `nativeKeyEvent` in `TrailerOverlay.kt`.
    - **Deprecated Usage** – Replaced deprecated `java.lang.Object()` with `kotlin.Any()` for Jetpack Compose `remember` keys in `CommonComponents.kt`.

#### Build Configuration
- **Dependency Management** – Updated `androidyoutubeplayer` to use the Gradle version catalog for better dependency management.

#### Dependency Updates
- **Kotlin**: 2.2.10 → 2.3.10
- **Compose BOM**: 2025.12.01 → 2026.01.01
- **Hilt**: 2.59 → 2.59.1
- **Ktor**: 3.3.3 → 3.4.0
- **Kotlinx Serialization**: 1.9.0 → 1.10.0
- **Compose UI/Foundation**: 1.10.0 → 1.10.2
- **Activity Compose**: 1.12.2 → 1.12.3
- **Navigation Compose**: 2.9.6 → 2.9.7

### Files Modified
- `tv/build.gradle.kts` – Version bumped to 0.26.13 (versionCode 116); dependency updates.
- `gradle/libs.versions.toml` – Added `androidyoutubeplayer` core version.
- `tv/src/main/AndroidManifest.xml` – Removed `android.hardware.type.television`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDiscoveryScreen.kt` – Removed redundant `else` branch.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/TrailerOverlay.kt` – Removed unnecessary safe calls.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/CommonComponents.kt` – Replaced `Object()` with `Any()`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaCard.kt` – Removed redundant `else` branch.
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/SeerrViewModel.kt` – Removed redundant `else` branch.

---
## 0.26.12

### New Features

#### Enhanced Movie Details
- **Detailed Release Dates** – Now displaying Theatrical, Digital, and Physical release dates for movies when available, based on the selected region.

### Technical Improvements

#### Language & Region Handling
- **Centralized Language-to-Region Logic** – Moved the `discoveryLanguageToRegion` mapping from `MediaInfoTable` to `CommonUtil.getRegionForLanguage`. This consolidating logic ensures consistent language-to-region mapping across the app (used for determining release dates).
- **Locale Retrieval Fix** – Replaced `firstOrNull()` on `LocaleList` with an explicit empty check and index access in `MediaInfoTable` to prevent potential crashes on certain Android versions/configurations where the extension function might be missing or behave unexpectedly.
- **Release Date Parsing Fix** – added `@SerialName("release_date")` annotation to `ReleaseDate` model in `MediaDetailsModels` to ensure API responses are correctly deserialized. Previously `releaseDate` might have been null if the JSON field was `release_date`.

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaInfoTable.kt` – Removed private mapping function; updated to use CommonUtil; fixed LocaleList access.
- `tv/src/main/java/ca/devmesh/seerrtv/util/CommonUtil.kt` – Added `getRegionForLanguage` function.
- `tv/src/main/java/ca/devmesh/seerrtv/model/MediaDetailsModels.kt` – Added `@SerialName` annotation to `releaseDate`.
- `tv/src/main/res/values*/strings.xml` – Added release date type labels.

---

## 0.26.11

### Bug Fixes

#### Movie/Series Genres – Genre switching
- **Genre selection now updates correctly when switching between genres** – Selecting a genre (e.g. Action), backing out, then selecting another (e.g. Adventure) now loads the correct genre’s content. Previously the shared MediaDiscoveryViewModel kept the prior genre’s results, and the LaunchedEffect only loaded when `searchResults.isEmpty()`, so the new genre was never fetched.
- **Load trigger logic adjusted** – The discovery LaunchedEffect now loads when results are empty *or* when not returning from media details for the same category, so switching genres triggers a reload while preserving scroll position when returning from details.

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDiscoveryScreen.kt` – Updated LaunchedEffect to call discovery methods when `!GridPositionManager.isReturningFromDetails(screenKey)` in addition to when `searchResults.isEmpty()`.

---

## 0.26.10

### Features

#### Trailer playback
- **Trailer Player setting** – In Settings, users can choose how trailers open: **YouTube app** (opens `youtube.com/watch?v=…` in the system YouTube app) or **In-app player** (fullscreen overlay with embedded player).
- **In-app trailer overlay** – When “In-app player” is selected, tapping “Watch Trailer” on media details opens a fullscreen overlay using the android-youtube-player library (WebView/IFrame API). Loading is indicated by a spinner; on error, a red circle with a white X is shown.
- **D-pad support in overlay** – Back closes the overlay; Left/Right scrub ±10 seconds; Enter/Center toggles play/pause. Focus stays on the overlay (player view is non-focusable).

### Technical

- **TrailerOverlay.kt** – New composable: `YouTubePlayerView` via AndroidView, lifecycle-aware init/release, key handling for Back/Left/Right/Enter, load/error/loaded states.
- **SharedPreferencesUtil** – Trailer player preference (`trailerPlayerYouTubeApp` / in-app); getter/setter for Settings and MediaDetails.
- **SettingsMenu** – New “Trailer Player” row with “YouTube app” / “In-app player” options.
- **MediaDetails** – Reads trailer player preference; opens YouTube Intent for app option or TrailerOverlay for in-app; passes YouTube video ID from media state.
- **MediaDetailsStateManager** – Trailer YouTube ID exposed for overlay.
- **MediaStatus** – “Watch Trailer” visibility/behavior wired to trailer URL and player preference.
- **Strings** – `settingsMenu_trailerPlayer`, `settingsMenu_trailerPlayer_youtubeApp`, `settingsMenu_trailerPlayer_inApp` added in all locales (values, de, es, fr, ja, nl, pt, zh).
- **tv/build.gradle.kts** – Bumped to 0.26.10 (versionCode 113); added `com.pierfrancescosoffritti.androidyoutubeplayer:core:13.0.0`.

### Files Modified
- `tv/build.gradle.kts` – Version 0.26.10, android-youtube-player dependency.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` – Trailer player preference, YouTube Intent vs TrailerOverlay.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` – Trailer Player setting row.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/TrailerOverlay.kt` – New file (in-app trailer overlay).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaStatus.kt` – Watch Trailer and player preference.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/state/MediaDetailsStateManager.kt` – Trailer YouTube ID.
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – Trailer player preference.
- `tv/src/main/res/values/strings.xml`, `values-de`, `values-es`, `values-fr`, `values-ja`, `values-nl`, `values-pt`, `values-zh` – Trailer Player strings.

---

## 0.26.9

### Bug Fixes

#### Media Browse – Filters
- **Filters no longer carry over between screens** – Entering Media Browse (Movies or Series) now always starts with default filters; filters are cleared on enter (LaunchedEffect) and on leave (DisposableEffect), so returning to the same mode shows "Filters" with 0 count and switching modes never leaves the wrong filters active.
- **Filters drawer no longer locks up when switching modes** – The Filters drawer always receives filters that match the current screen’s media type; if the ViewModel had movie filters while on Series (or vice versa), the drawer now gets default filters for the current screen instead of mismatched ones.

#### Top Bar – Browse Screens
- **Hide current browse icon on Movies/Series screens** – On Movies browse the Movies icon is hidden; on Series browse the Series icon is hidden, so the same screen is not pushed again and the bar only shows the other browse option plus Settings and Search.
- **Top bar D-pad no wrap** – Left/right between top bar icons no longer wraps at the ends on any screen (main with 4 icons, or browse with 3 icons); focus stops at Settings (left) and Search (right).
- **Enter on current browse icon is no-op** – Selecting the Movies icon when already on Movies browse (or Series when on Series browse) does nothing instead of nesting the same screen.

### Technical Improvements

#### Media Browse
- **MainTopBar** – Added `showMoviesIcon` and `showSeriesIcon` (default `true`); Movies and Series icons are conditionally rendered so the current browse screen can hide its own icon.
- **MediaBrowseScreen** – Resets filters on enter and on dispose; passes `showMoviesIcon` / `showSeriesIcon` based on `mediaType`; when moving focus to the top bar, focuses the other browse icon; Filters drawer receives `filtersForDrawer` that matches `mediaType`.
- **TopBarController** – Left/right handlers branch on `browse/movies` vs `browse/series` vs other routes so only visible icons are in the focus chain and ends do not wrap; Enter on Movies/Series no-ops when already on that browse route.

### Files Modified
- `tv/build.gradle.kts` – Bumped version to 0.26.9 (versionCode 112).
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaBrowseScreen.kt` – Filter reset on enter/leave; drawer filter guard; top bar icon visibility and initial top-bar focus.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MainTopBar.kt` – `showMoviesIcon` / `showSeriesIcon`; conditional Series and Movies icon rendering.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/TopBarController.kt` – Route-aware left/right (no wrap); Enter no-op when already on same browse screen.

---

## 0.26.8

### Bug Fixes

#### Jellyfin Authentication
- **Fixed "Jellyfin hostname already configured" auth failure** – When Jellyfin returns this error, the app now retries with a simple username/password login (`/auth/jellyfin`) instead of the full request body, allowing authentication to succeed when the hostname is already set.
- **Added JellyfinLoginRequest model** – New serializable data class for the simple Jellyfin login payload used in the retry flow.

### Documentation / Project

#### README
- **Updated badges** – Added Cursor AI development badge, Discord badge, and applied `style=for-the-badge` to license, version, GitHub release, and downloads badges for consistent styling.

### Files Modified
- `README.md` – Cursor and Discord badges; badge styling.
- `tv/build.gradle.kts` – Bumped version to 0.26.8 (versionCode 111).
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` – Added `JellyfinLoginRequest`, retry logic for "Jellyfin hostname already configured" with simple login.

---

## 0.26.7

### Bug Fixes

#### Splash / Update Flow
- **Fixed race between update check and config validation** – On direct flavor, config validation (and `onContinue`) now waits for the startup update check to finish, so the app no longer navigates away from splash before deciding whether to show the update dialog.
- **Update dialog dismiss now clears state** – Closing the update-available dialog (via back or dismiss) now sets `showUpdateDialog = false` and clears `updateInfoForDialog`, so the dialog closes correctly and state stays in sync.

#### Config / Language
- **Language step only when no language set** – The config wizard shows the language selection step only when the user has not yet chosen a language (`SharedPreferencesUtil.getAppLanguage(context) == null`); otherwise it goes straight to config selection.
- **Language preference no longer auto-persisted** – System language is used for the session only when no preference exists; the app no longer writes a resolved system language to preferences until the user explicitly selects a language on the language screen.

### Technical Improvements

#### Config Screen – Language Selection UX
- **Simplified language step navigation** – Removed the separate focusable “Next” button; Enter on a language now both selects it and advances. D-pad navigation is list-only (no index -1 for Next).
- **Language step layout** – `ConfigStepLayout` for the language step no longer receives `onNext`, `nextButtonText`, or `nextButtonFocused`; selection + advance is handled by the controller.

#### Update System
- **Version comparison testability** – `compareVersions` in `UpdateManager` is now a top-level `internal` function so it can be covered by unit tests.
- **Unit tests for version comparison** – Added `UpdateManagerVersionTest` to verify semantic version comparison and the direct-flavor “update available” logic.

### Files Modified
- `tv/build.gradle.kts` – Bumped version to 0.26.7 (versionCode 110).
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – Added `updateCheckComplete` state and gated config validation on it; passed through to `SplashScreen`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/ConfigScreen.kt` – Language step visibility from stored preference; simplified language controller (no Next focus); language step uses null next button.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` – Update dialog `onDismissRequest` and `onClose` clear `showUpdateDialog` and `updateInfoForDialog`.
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SplashScreen.kt` – Added `updateCheckComplete` parameter; `onContinue` only when update check complete and (auth complete or not configured).
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` – `resolveAppLanguage` no longer persists system language; only persists when user selects on language screen.
- `tv/src/main/java/ca/devmesh/seerrtv/util/UpdateManager.kt` – Moved `compareVersions` to top-level `internal fun` for tests.

### Files Added
- `tv/src/test/java/ca/devmesh/seerrtv/util/UpdateManagerVersionTest.kt` – Unit tests for `compareVersions` and update-availability logic.

---

## 0.26.6

### Bug Fixes

#### Splash / Update Flow
- **Fixed splash behavior after update dialog closes** - closing the update dialog now keeps the splash screen visible until the user explicitly continues (direct flavor) or automatic navigation occurs (Play flavor), preventing premature transition away from splash.

#### Issue Models Annotation
- **Resolved future Kotlin annotation target warning** - updated `PrecannedIssue` to use `@param:StringRes` so the `descriptionResId` annotation target remains stable with upcoming Kotlin changes.

### Technical Improvements

#### Build & Tooling
- **Refined Kotlin plugin wiring** - switched top-level Kotlin serialization plugin to `id("org.jetbrains.kotlin.plugin.serialization") … apply false` and applied it only in the TV module for clearer, AGP 9–compatible configuration.
- **Hilt plugin compatibility update** - bumped Hilt to `2.59` (compiler and runtime) to align with AGP 9.0.0 and Kotlin 2.2.10.
- **Deprecated Android Gradle flags cleaned up** - removed obsolete migration toggles from `gradle.properties` and adopted current defaults to eliminate AGP deprecation warnings.
- **KSP + built‑in Kotlin bridge** - enabled `android.disallowKotlinSourceSets=false` to allow KSP’s current `kotlin.sourceSets` usage to work with AGP 9’s built‑in Kotlin integration.
- **Version catalog consolidation** - moved the JUnit 4 test dependency to the Gradle version catalog and updated the TV module to use `libs.junit` for unit tests.

#### Build Output Visibility
- **Automatic build output printing** - added a `printBuildOutputs` Gradle task in the TV module and wired it to run after key assemble tasks so APK (and future AAB) paths are printed at the end of TV builds.

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – adjusted splash/update dialog flow so closing the dialog no longer forces splash off, and `onContinue` controls navigation for direct flavor only.
- `tv/src/main/java/ca/devmesh/seerrtv/model/IssueModels.kt` – updated `PrecannedIssue` to use `@param:StringRes` for `descriptionResId`.
- `tv/build.gradle.kts` – bumped version to 0.26.6 (versionCode 109), applied Kotlin serialization plugin explicitly, and added `printBuildOutputs` task plus assemble hooks.
- `build.gradle.kts` – switched Kotlin serialization plugin to `id("org.jetbrains.kotlin.plugin.serialization") … apply false`.
- `gradle/libs.versions.toml` – updated Hilt Android and compiler to 2.59 and added a version-catalog entry for JUnit.
- `gradle.properties` – removed deprecated AGP flags, set `android.dependency.useConstraints=false`, disabled configuration cache comment, and added `android.disallowKotlinSourceSets=false`.

---

## 0.26.5

### Bug Fixes

#### Settings Menu - Default Streaming Region Navigation
- **Fixed DPAD navigation in Default Streaming Region submenu** - users can now navigate up/down the list and select items using DPAD controls
- **Removed mouse click handlers** - RadioButton onClick handlers removed to prevent mouse-only interactions on Android TV
- **Unified navigation pattern** - Default Streaming Region submenu now follows the same navigation pattern as Discovery Language submenu
- **Enhanced controller integration** - controller now properly handles up/down navigation and Enter key selection for Default Streaming Region

### Technical Improvements

#### Settings Menu Controller Enhancements
- **Added regions state management** - controller now tracks regions count and list for proper navigation bounds
- **Improved key event handling** - Default Streaming Region navigation now handled through controller's handleKeyEvent method
- **Consistent navigation flow** - all submenus now use the same navigation pattern for better maintainability
- **Removed conflicting event handlers** - eliminated onPreviewKeyEvent that was interfering with controller's key handling

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` - Fixed DPAD navigation for Default Streaming Region submenu, removed onClick handlers, enhanced controller integration

---

## 0.26.4

### Major Features

#### GitHub Releases Integration
- **Migrated update system to GitHub Releases API** - direct flavor now fetches updates directly from GitHub Releases instead of custom update.json files
- **Automatic update detection** - app checks `https://api.github.com/repos/devmesh-git/seerrtv/releases/latest` for the latest release
- **Semantic version comparison** - uses semantic versioning (e.g., "0.26.4" vs "0.26.3") to determine if updates are available
- **Automatic APK detection** - automatically finds and uses the first `.apk` file in GitHub release assets

### Technical Improvements

#### Update System Refactoring
- **Removed legacy update.json system** - completely removed custom JSON update file generation and parsing
- **Simplified UpdateManager** - streamlined code to only handle GitHub Releases API format
- **Cleaner build process** - removed `generateUpdateJson` Gradle task and related build configuration
- **Enhanced error handling** - improved error messages and logging for GitHub API interactions

#### Build Configuration
- **Removed WriteUpdateJsonTask** - eliminated custom Gradle task for generating update.json
- **Simplified build outputs** - direct release builds now only generate APK files
- **Updated build messages** - added guidance to upload APK to GitHub Releases

### Documentation Updates
- **Updated README.md** - removed references to legacy update.json system
- **Updated release workflow** - documented GitHub Releases upload process
- **Updated sideload builds section** - now points to GitHub Releases instead of legacy website

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/util/UpdateManager.kt` - Migrated to GitHub Releases API, removed legacy JSON parsing
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SplashScreen.kt` - Updated default update URL to GitHub API
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` - Updated default update URL to GitHub API
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Updated hardcoded update URL to GitHub API
- `tv/build.gradle.kts` - Removed WriteUpdateJsonTask and generateUpdateJson task registration, simplified build output
- `README.md` - Updated to reflect GitHub Releases workflow and removed legacy update.json references

---

## 0.26.3

### Major Features

#### First Open Source Release
- **Initial open source release** - SeerrTV is now fully open source and available to the community
- **Comprehensive documentation** - added complete documentation suite for contributors and users
- **Community infrastructure** - established GitHub workflows and templates for open source collaboration

### Documentation & Project Infrastructure

#### New Documentation Files
- **CHANGELOG.md** - comprehensive version history and release notes
- **LICENSE** - open source license (Apache 2.0)
- **CONTRIBUTING.md** - contributor guidelines and development workflow
- **CODE_OF_CONDUCT.md** - community code of conduct
- **SECURITY.md** - security policy and reporting guidelines
- **README.md** - comprehensive project documentation with features, setup, and usage

#### GitHub Infrastructure
- **Issue templates** - bug report and feature request templates for better issue tracking
- **Pull request template** - standardized PR template for contributions
- **FUNDING.yml** - funding configuration for project support

### Codebase Cleanup

#### Project Organization
- **Enhanced .gitignore** - improved IDE settings and build artifact exclusions
- **Code style configuration** - standardized formatting rules for consistent codebase
- **IDE configuration** - added proper IDE settings for Android Studio and VSCode
- **Build configuration cleanup** - removed unused configurations and streamlined build process

#### UI/UX Improvements
- **SplashScreen layout improvements** - improved version display and centered message scrolling
- **Branding removal** - removed commercial branding elements for open source release

### Files Added
- `.github/ISSUE_TEMPLATE/bug_report.md` - Bug report template
- `.github/ISSUE_TEMPLATE/feature_request.md` - Feature request template
- `.github/pull_request_template.md` - Pull request template
- `.github/FUNDING.yml` - Funding configuration
- `CHANGELOG.md` - Version history
- `LICENSE` - Apache 2.0 License
- `CONTRIBUTING.md` - Contribution guidelines
- `CODE_OF_CONDUCT.md` - Code of conduct
- `SECURITY.md` - Security policy
- `.cursor/rules/seerrtv.mdc` - Cursor IDE rules
- `.idea/` configuration files - IDE settings
- `.vscode/` configuration files - VSCode settings
- `docs/CLOUDFLARE_CONFIGURATION.md` - Cloudflare setup documentation
- `docs/SIGNING_SETUP.md` - Signing configuration documentation

### Files Modified
- `.gitignore` - Enhanced with additional IDE settings
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SplashScreen.kt` - Improved layout and message scrolling
- `README.md` - Complete rewrite for open source release
- Build configuration files - Cleanup and standardization

---

## 0.26.2

### Major Features

#### Application Localization
- **Independent App Language** - User interface language is now independent of Discovery Language
- **Language Selection Flow** - Initial setup wizard now begins with language selection
- **Automatic Migration** - Existing users automatically use system default language (if supported) or English
- **Settings Integration** - New "App Language" option in Settings Menu for changing UI language on the fly

### UI/UX Improvements

#### Settings Menu Enhancements
- **Refined Menu Order** - Reorganized menu for better usability: Config, App Language, Discovery, Region, Folder, Clock, Update, About
- **Smart Auto-Scrolling** - Menu now proactively scrolls to keep selected items visible and away from screen edges
- **Title Visibility** - Auto-scroll ensures "Settings" title is always visible when navigating to the top
- **Smoother Navigation** - Improved index handling and scroll animations

### Bug Fixes

#### Localization & UI
- **Fixed Settings Menu Ambiguity** - Resolved overload resolution ambiguity in `SettingsMenu.kt`
- **Missing Translations** - Added `settingsMenu_appLanguage` string resource to all supported languages (de, es, fr, ja, nl, pt, zh)
- **Compilation Fixes** - Resolved syntax errors in ConfigScreen wizard logic

### Dependency Updates

#### Core Dependencies
- **Kotlin**: 2.1.0 → 2.1.21
- **KSP**: 2.1.0-1.0.28 → 2.1.21-2.0.1 (upgraded to KSP2)
- **Ktor**: 3.3.0 → 3.3.3
- **Android Gradle Plugin**: 8.13.1 → 8.13.2

#### AndroidX Libraries
- **Compose BOM**: 2025.09.00 → 2025.12.01
- **Foundation**: 1.9.1 → 1.10.0
- **UI**: 1.9.1 → 1.10.0
- **Lifecycle Runtime KTX**: 2.9.4 → 2.10.0
- **Lifecycle ViewModel KTX**: 2.9.4 → 2.10.0
- **Lifecycle Runtime Compose**: 2.9.4 → 2.10.0
- **Activity Compose**: 1.11.0 → 1.12.2
- **Navigation Compose**: 2.9.4 → 2.9.6
- **Webkit**: 1.14.0 → 1.15.0

#### Other Dependencies
- **Hilt Android**: 2.57.1 → 2.57.2
- **Hilt Compiler**: 2.57.1 → 2.57.2
- **ZXing Core**: 3.5.3 → 3.5.4
- **Gradle Versions Plugin**: 0.52.0 → 0.53.0

### Build Configuration

#### Gradle Settings
- **Increased Metaspace Memory** - MaxMetaspaceSize increased from 512m to 1024m to resolve out-of-memory errors during compilation
- **Updated Java Home Path** - Changed to use Android Studio's bundled JBR
- **Enhanced Plugin Resolution** - Added Maven Central as first repository and KSP resolution strategy in `settings.gradle.kts`
- **Version Catalog Integration** - Updated build files to use version catalog for Kotlin version instead of hardcoded values

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Locale context wrapping
- `tv/src/main/java/ca/devmesh/seerrtv/ui/ConfigScreen.kt` - Added Language Selection step
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` - Added App Language, reordered items, fixed scrolling
- `tv/src/main/java/ca/devmesh/seerrtv/util/LocaleContextWrapper.kt` - New utility for context wrapping
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` - App language persistence
- `tv/src/main/res/values-*/strings.xml` - Added missing translation
- `tv/build.gradle.kts` - Version bump to 0.26.2 (versionCode 105)
- `build.gradle.kts` - Updated to use version catalog for Kotlin version
- `gradle/libs.versions.toml` - Updated all dependency versions
- `gradle.properties` - Increased MetaspaceSize to 1024m, updated Java home path
- `settings.gradle.kts` - Added Maven Central first, KSP resolution strategy

---

## 0.26.1

### Bug Fixes

#### Authentication Race Condition
- **Fixed intermittent authentication failures on app startup** - resolved issue where first authentication attempt would fail with 500 error but subsequent attempts would succeed
- **Added client initialization delay** - 100ms delay after HTTP client refresh to ensure client is fully ready before making requests
- **Improved error handling in refreshClient()** - gracefully handles cases where client might already be closed
- **Enhanced logging** - added token validation logging to help diagnose authentication issues

#### Authentication Retry Logic
- **Automatic retry for transient 500 errors** - authentication now automatically retries up to 2 times (3 total attempts) when receiving 500 server errors
- **Smart retry timing** - 500ms delay between retry attempts to allow server/client to stabilize
- **Better error reporting** - distinguishes between retryable 500 errors and other authentication failures

#### Filter Drawer Performance
- **Optimized scroll behavior** - filter list scrolling now only occurs when selected item is outside visible viewport
- **Reduced unnecessary animations** - prevents scrolling when item is already visible, improving performance
- **Improved scroll timing** - added small delay to ensure UI has updated before calculating visibility

### Technical Improvements

#### Startup Sequence Optimization
- **Separated update check from configuration validation** - update check now runs in separate LaunchedEffect to prevent interference
- **Better lifecycle management** - clearer separation of concerns between update checking and configuration validation

#### Code Quality
- **Enhanced error handling** - improved exception handling in HTTP client refresh
- **Better logging** - added diagnostic logging for authentication token validation
- **Performance optimizations** - reduced unnecessary scroll operations in filter lists

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Added delay after config update, separated update check LaunchedEffect
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` - Added retry logic, token validation logging, improved refreshClient() error handling
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FiltersDrawer.kt` - Optimized scroll behavior for filter lists
- `tv/build.gradle.kts` - Version bump to 0.26.1 (versionCode 104)

---

## 0.26.0

### Major Features

#### Unified Media Browse Screens
- **New MediaBrowseScreen component** - unified browsing interface for both Movies and Series with consistent UI/UX
- **Grid-based media browsing** with 6-column layout optimized for Android TV
- **Infinite scroll pagination** with automatic loading of additional results
- **Position and selection persistence** - grid position and selected item are preserved when navigating to media details and returning
- **Smart state management** - separate state tracking for Movies and Series browse screens
- **Seamless navigation** - integrated with existing navigation system and D-pad controls

#### Comprehensive Filtering System
- **Advanced FiltersDrawer component** - slide-in drawer panel with full D-pad navigation support
- **Multi-screen filter interface** with 13+ filter categories:
  - Release Date / First Air Date (date range selection)
  - Genres (multi-select with search)
  - Keywords (searchable multi-select)
  - Original Language (single selection)
  - Content Rating (multi-select with region support)
  - Runtime (min/max range)
  - User Score (TMDB rating range)
  - Vote Count (min/max range)
  - Studios (Movies only - searchable single selection)
  - Networks (TV only - searchable multi-select)
  - Streaming Services (multi-select with region support)
  - Region (for content ratings and watch providers)
- **Active filter count indicator** - displays number of active filters on filter button
- **Clear all filters** functionality with single action
- **Filter state persistence** - filters are preserved when navigating away and returning
- **Smart filter loading** - filter options loaded on-demand when drawer opens
- **Region-aware filtering** - supports different regions for content ratings and streaming services

#### Sort Menu System
- **New SortMenu component** - slide-out menu with D-pad navigation matching RequestModal style
- **Media-type specific sorting**:
  - Movies: Popularity, Release Date, TMDB Rating, Title (A→Z / Z→A)
  - Series: Popularity, First Air Date, TMDB Rating, Title (A→Z / Z→A)
- **Bidirectional sorting** - toggle between ascending/descending for each sort option
- **Visual sort indicators** - checkmarks show currently selected sort option and direction
- **Sort state persistence** - sort preferences saved per media type

#### Enhanced Search Experience
- **CustomSearchBar component** - reusable search bar with consistent styling across the app
- **D-pad optimized navigation** - proper focus handling for Android TV
- **Keyboard integration** - Enter key opens on-screen keyboard for text input
- **Smart focus management** - automatic navigation to results grid when results are available
- **Inline search** - search results update in real-time as user types
- **Search state management** - search query preserved during navigation

#### Discovery Grid Component
- **Extracted DiscoveryGrid component** - reusable grid component for displaying media in grid layout
- **Optimized infinite scroll** - triggers loading when within 3 rows of bottom
- **Loading indicators** - shows progress when loading more results
- **Empty state handling** - proper messaging when no results are found
- **Grid position tracking** - maintains scroll position and selection state

### Technical Improvements

#### Data Models
- **New BrowseModels.kt** - comprehensive data models for browse functionality:
  - `MediaFilters` - complete filter state with all filter types
  - `SortOption` - enum-based sort options with API parameter mapping
  - Filter validation and active count calculation
- **New FilterModels.kt** - filter-related data structures:
  - `FilterLanguage` - language selection model
  - Additional filter option models

#### ViewModel Enhancements
- **MediaDiscoveryViewModel refactoring** - converted from ViewModel to AndroidViewModel for context access
- **Browse-specific state flows**:
  - `currentFilters` - tracks active filter state
  - `currentSort` - tracks current sort option
  - `activeFilterCount` - count of active filters
  - Filter option state flows (regions, languages, content ratings, keywords, studios, networks, watch providers)
- **New browse methods**:
  - `loadPopularMovies()` / `loadPopularSeries()` - initial browse screen loading
  - `browseMovies()` / `browseSeries()` - browse with filters and sorting
  - `applyFilters()` - apply new filters and reset pagination
  - `applySort()` - apply new sort option
  - `loadFilterOptions()` - load available filter options
  - `loadGenres()`, `loadStudios()`, `loadNetworks()`, `loadWatchProviders()` - filter option loaders
- **Enhanced pagination** - supports browse mode pagination with filter/sort state
- **Discovery mode tracking** - new `MOVIE_BROWSE` and `TV_BROWSE` modes

#### API Service Enhancements
- **New browseMedia() method** - comprehensive browse API integration:
  - Maps MediaFilters to Jellyseerr/TMDB discover endpoint parameters
  - Supports all filter types (dates, genres, keywords, language, ratings, runtime, scores, votes, studios, networks, watch providers)
  - Handles pagination with state management
  - Region-aware parameter construction
- **Enhanced discoverMovies() and getPopularSeries()** - support for browse mode
- **New filter option endpoints**:
  - Region, language, content rating loading
  - Keyword search
  - Studio/company search
  - Network search
  - Watch provider loading with region support
- **Seerr server support** - added detection and support for Seerr API (in addition to Overseerr/Jellyseerr)
- **URL normalization improvements** - better hostname handling and URL construction
- **Enhanced error messages** - updated to include Seerr in server detection messages

#### State Management
- **GridPositionManager enhancements**:
  - `saveSelection()` / `getSavedSelection()` - selection state persistence
  - `savePosition()` / `getSavedPosition()` - scroll position persistence
  - `saveBrowseFilters()` / `getSavedBrowseFilters()` - filter state persistence
  - `saveBrowseSort()` / `getSavedBrowseSort()` - sort state persistence
  - `clearScreenState()` - clear all state for a screen
  - `clearBrowseState()` - clear only filter/sort state
- **Screen-specific state keys** - separate state management for Movies and Series browse screens
- **Returning from details tracking** - flags to detect when returning from media details screen

#### Navigation Enhancements
- **NavigationManager updates**:
  - `navigateToMoviesBrowse()` - navigate to Movies browse screen
  - `navigateToSeriesBrowse()` - navigate to Series browse screen
  - Enhanced debug logging for navigation tracking
- **New browse routes** - "browse/movies" and "browse/series" routes added to navigation graph
- **D-pad configuration** - new ScreenDpadConfig for browse screens with TopBar, Search, Grid sections

#### Focus Management
- **AppFocusManager integration** - browse screens integrated with global focus management
- **DpadController support** - full D-pad navigation support for browse screens
- **Modal focus handling** - proper focus management when SortMenu or FiltersDrawer are open
- **Focus restoration** - focus properly restored when returning from media details

### UI/UX Improvements

#### Component Architecture
- **Modular component design** - extracted reusable components:
  - `MediaBrowseScreen` - main browse screen
  - `DiscoveryGrid` - grid display component
  - `CustomSearchBar` - search input component
  - `SortMenu` - sort selection menu
  - `FiltersDrawer` - filter selection drawer
  - `FilterControls` - individual filter control components
- **Consistent styling** - all components follow Material Design 3 guidelines
- **TV-optimized interactions** - all components designed for D-pad navigation

#### Filter Controls
- **Date range pickers** - intuitive date selection for release dates
- **Multi-select lists** - checkbox-based selection for genres, keywords, networks, streaming services
- **Single-select lists** - radio button style for language, studio selection
- **Range sliders** - for runtime, user score, vote count
- **Searchable lists** - keyword, studio, network search with real-time results
- **Clear selection options** - easy reset for individual filters

#### Visual Enhancements
- **Active filter indicators** - visual feedback for applied filters
- **Loading states** - proper loading indicators during API calls
- **Empty states** - user-friendly messages when no results found
- **Focus highlights** - clear visual feedback for D-pad navigation
- **Modal animations** - smooth slide-in/out animations for menus and drawers

### Internationalization

#### New String Resources
- **Browse screen strings** - Movies, Series, No results
- **Sort menu strings** - Sort By, Popularity, Release Date, First Air Date, TMDB Rating, Title A→Z
- **Filter strings** - comprehensive filter-related strings:
  - Filter section names (Release Date, Genres, Keywords, etc.)
  - Filter control labels (From, To, Min, Max, etc.)
  - Content rating labels (NR, G, PG, PG-13, R, NC-17)
  - Language names (English, Spanish, French, etc.)
  - Filter actions (Clear All, Clear Selection, Apply Range, etc.)
- **Updated existing strings** - references to "Overseerr/Jellyseerr" updated to include "Seerr"
- **Plural support** - proper plural forms for Sonarr/Radarr server counts

#### Localization Updates
- All new strings localized across all supported languages:
  - English (en)
  - German (de)
  - Spanish (es)
  - French (fr)
  - Japanese (ja)
  - Dutch (nl)
  - Portuguese (pt)
  - Chinese (zh)

### Bug Fixes

#### Media Discovery Screen
- **Refactored MediaDiscoveryScreen** - simplified to use shared MediaBrowseScreen component
- **Improved state management** - better handling of search vs browse modes
- **Enhanced error handling** - better error messages and recovery

#### Settings Menu
- **Default streaming region setting** - new setting for default watch provider region
- **Enhanced settings persistence** - better state management for settings

#### Configuration Screen
- **Seerr server detection** - added support for detecting Seerr servers
- **Updated help text** - references updated to include Seerr

### Build Configuration

#### Version Updates
- **Version Code**: 102 → 103
- **Version Name**: 0.25.16 → 0.26.0
- **NDK Version**: 27.0.12077973
- **Build Tools Version**: 36.1.0

### Files Added
- `tv/src/main/java/ca/devmesh/seerrtv/model/BrowseModels.kt` - Browse data models
- `tv/src/main/java/ca/devmesh/seerrtv/model/FilterModels.kt` - Filter data models
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaBrowseScreen.kt` - Unified browse screen
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/DiscoveryGrid.kt` - Reusable grid component
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/CustomSearchBar.kt` - Reusable search bar
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/SortMenu.kt` - Sort selection menu
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FiltersDrawer.kt` - Filter selection drawer
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/FilterControls.kt` - Filter control components

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Browse route handling, Seerr support
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` - Browse API methods, Seerr detection, filter endpoints
- `tv/src/main/java/ca/devmesh/seerrtv/viewmodel/MediaDiscoveryViewModel.kt` - Browse functionality, filter management
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDiscoveryScreen.kt` - Refactored to use MediaBrowseScreen
- `tv/src/main/java/ca/devmesh/seerrtv/ui/ConfigScreen.kt` - Seerr detection updates
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` - Default streaming region setting
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MainTopBar.kt` - Browse screen integration
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/TopBarController.kt` - Browse navigation support
- `tv/src/main/java/ca/devmesh/seerrtv/navigation/NavigationManager.kt` - Browse route methods
- `tv/src/main/java/ca/devmesh/seerrtv/ui/focus/AppFocusManager.kt` - Browse focus integration
- `tv/src/main/java/ca/devmesh/seerrtv/ui/focus/DpadController.kt` - Browse D-pad support
- `tv/src/main/java/ca/devmesh/seerrtv/ui/focus/ScreenDpadConfigs.kt` - Browse screen D-pad config
- `tv/src/main/java/ca/devmesh/seerrtv/ui/position/GridPositionManager.kt` - Browse state persistence
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` - Default streaming region support
- `tv/src/main/res/values/strings.xml` - New browse, sort, filter strings
- `tv/src/main/res/values-*/strings.xml` - Localized new strings (de, es, fr, ja, nl, pt, zh)
- `tv/build.gradle.kts` - Version bump, build tools update

---

## 0.25.16

### UI/UX Enhancements

#### Splash Messaging – Sonarr/Radarr
- Show HD/4K split only when at least one 4K server is configured per server type
- When no 4K servers exist, display a simplified total-only message (no HD/4K breakdown)

#### Media Card Status Icons
- **Added deleted status icon** - custom trash can icon displays when media has status 7 (DELETED) from Jellyseerr
- **Added blacklisted status icon** - custom prohibition/blocked icon displays when media has status 6 (BLACKLISTED) from Jellyseerr
- **Enhanced status priority system** - deleted status (7) takes highest priority, followed by blacklisted (6), then existing statuses
- **Consistent icon design** - both new icons follow the established pattern with colored backgrounds and semantic visual representations

#### Status Icon System
- **CustomTrashIcon** - red circular icon with trash can design for deleted media
- **CustomBlockedIcon** - black circular icon with prohibition symbol for blacklisted media
- **Improved status hierarchy** - proper priority ordering: Deleted > Blacklisted > Available > Partially Available > Pending > Not Requested
- **Dual-tier support** - icons work for both regular and 4K status fields

### Technical Improvements
- **Enhanced getMediaInfoIcon function** - now properly handles all Jellyseerr status values (1-7)
- **Canvas-based icon rendering** - custom drawn icons for consistent visual quality
- **Color scheme alignment** - icons use colors matching the RequestStatus system

### Internationalization
- Added localized strings for simplified total-only Sonarr/Radarr messages across all supported locales (en, de, es, fr, ja, nl, pt, zh)

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` – conditional messaging for Sonarr/Radarr counts on splash
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/MediaCard.kt` – added CustomTrashIcon and CustomBlockedIcon composables, updated getMediaInfoIcon function
- `tv/src/main/res/values/strings.xml` – added total-only strings
- `tv/src/main/res/values-de/strings.xml` – localized total-only strings
- `tv/src/main/res/values-es/strings.xml` – localized total-only strings
- `tv/src/main/res/values-fr/strings.xml` – localized total-only strings
- `tv/src/main/res/values-ja/strings.xml` – localized total-only strings
- `tv/src/main/res/values-nl/strings.xml` – localized total-only strings
- `tv/src/main/res/values-pt/strings.xml` – localized total-only strings
- `tv/src/main/res/values-zh/strings.xml` – localized total-only strings

---

## 0.25.15

### Major Features

#### Issue Permission System Integration
- **Permission-based issue functionality** - full integration of Jellyseerr's VIEW_ISSUES and CREATE_ISSUES permissions
- **Smart modal routing** - automatically routes users to appropriate modals based on their permissions
- **Conditional UI rendering** - ISSUE button and New Issue button visibility controlled by user permissions
- **MANAGE_ISSUES support** - users with MANAGE_ISSUES permission get both view and create capabilities
- **Graceful permission handling** - UI adapts seamlessly when users have partial permissions

### UI/UX Enhancements

#### Permission-Aware Issue Interface
- **Hidden ISSUE button** when user lacks any issue permissions - completely removed from UI and DPAD navigation
- **Conditional New Issue button** in IssueDetailsModal - only shown to users with CREATE_ISSUES permission
- **Smart modal selection** based on permissions:
  - VIEW_ISSUES only: clicking ISSUE goes to view existing issues (create button hidden)
  - CREATE_ISSUES only: clicking ISSUE goes directly to create new issue (skips view modal)
  - Both permissions: normal flow (view if issues exist, else create)
- **Centered button layout** when New Issue button is hidden for better visual balance

#### Enhanced DPAD Navigation
- **Smart navigation skipping** - DPAD navigation automatically bypasses ISSUE button when user lacks permissions
- **Seamless flow preservation** - Up from top action button goes directly to TopBar when ISSUE is hidden
- **Consistent behavior** - Down from OVERVIEW goes to first action button when ISSUE is hidden
- **No dead-end navigation** - all navigation paths properly skip unavailable buttons

### Bug Fixes

#### Media Details Tag Scrolling
- **Fixed tag visibility issue** when navigating through many tags - screen now scrolls automatically to keep selected tag visible
- **Improved viewport calculation** - uses fixed 900px viewport height based on actual Android TV screen dimensions instead of percentage-based calculation
- **Enhanced tag position tracking** - properly accounts for content offset (poster, action buttons, overview) above tags section
- **Smart scroll triggering** - scrolls only when tag is outside visible viewport, with proper bounds checking
- **Better scroll positioning** - positions tags with appropriate padding (120px) for optimal visibility
- **Added selectedTagIndex to scroll dependencies** - ensures scroll effect triggers when navigating between tags, not just when entering tags section

#### Splash Screen Error Handling
- **Fixed authentication error handling** - all connection and validation errors now properly trigger authentication error modal
- **Consistent error flow** - base connection failures, authentication failures, and Cloudflare errors all use unified error handling
- **Improved user experience** - users can retry authentication or reconfigure without restarting the app
- **Better error recovery** - proper error state management throughout the validation process

### Technical Improvements

#### Permission Helper Functions
- **Added canViewIssues()** - checks for VIEW_ISSUES, MANAGE_ISSUES, or ADMIN permissions
- **Added canCreateIssues()** - checks for CREATE_ISSUES, MANAGE_ISSUES, or ADMIN permissions
- **Null-safe permission handling** - proper handling of missing or null permission values
- **Centralized permission logic** in CommonUtil for consistent checks across the app

#### Modal Controller Enhancements
- **IssueDetailsModalController** updated to handle conditional New Issue button navigation
- **Smart button navigation** - Up/Down/Left/Right navigation adapts when New Issue button is hidden
- **No navigation to hidden elements** - controller prevents focus on unavailable buttons
- **Maintained backward compatibility** with default parameter values

#### MediaDetails Integration
- **Permission checks on screen load** - retrieves and validates user permissions immediately
- **hasAnyIssuePermission flag** - combined permission check for simplified DPAD logic
- **Enhanced Enter key handler** - routes to appropriate modal based on specific permissions
- **Consistent state management** across all permission-related UI elements

### Security Improvements
- **Enforced permission boundaries** - users cannot access functionality beyond their permissions
- **Server-side permission validation** - relies on Jellyseerr's permission system
- **Graceful permission denial** - UI elements hidden rather than showing error messages
- **No permission bypass paths** - all routes to issue functionality check permissions

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/util/CommonUtil.kt` - Added permission helper functions (canViewIssues, canCreateIssues)
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` - Integrated permission checks, updated DPAD navigation, and fixed tag scrolling visibility
- `tv/src/main/java/ca/devmesh/seerrtv/ui/IssueDetailsModal.kt` - Added conditional New Issue button rendering based on permissions
- `tv/src/main/java/ca/devmesh/seerrtv/ui/IssueModalController.kt` - Enhanced navigation to skip hidden buttons when permissions are missing
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Fixed authentication error handling for all validation failure scenarios
- `tv/build.gradle.kts` - Version bump to 0.25.15 (versionCode 101)

---

## 0.25.14

### Bug Fixes

#### Emby Playback - Movies and Series
- **CRITICAL FIX: Emby playback now works correctly for both movies and series** - resolved issue where playback would drop users at the Emby home screen instead of the specific media item
- **Fixed itemId extraction** - now prioritizes parsing `mediaUrl` to get the correct item ID instead of using incorrect `externalServiceId`
- **Enhanced deep link support** - implemented proper `emby://item/{serverId}/{itemId}` URI scheme for Emby TV app
- **Dual-method launch strategy** - tries deep link first, falls back to StartupActivity with intent extras if needed
- **Server context preservation** - properly extracts and passes serverId from mediaUrl to maintain authentication context

#### Request Modal - Tag Selection
- **Fixed tag selection visibility** - tags menu now appears when server has 1 or more tags (previously required 2+ tags)
- **Changed visibility logic** from `tagsCount > 1` to `tagsCount > 0` to properly support single-tag servers
- **Improved user experience** - users can now select tags even when only one tag is configured

### Technical Improvements
- **Rewrote getEmbyPlayUrl()** to prefer URL fragment parsing over externalServiceId (which was pointing to wrong items for both movies and series)
- **Added comprehensive deep link implementation** with proper serverId/itemId structure
- **Enhanced fallback chain** with two Emby TV methods before trying regular Android app
- **Improved logging** throughout the Emby launch process for easier debugging
- **Fixed tag menu visibility logic** in RequestModalController for proper single-tag support

### User Impact
- **Movies now launch correctly** to their detail/playback screen in Emby TV
- **Series now launch correctly** to their detail/playback screen in Emby TV (previously was broken)
- **Consistent behavior** across all media types with proper navigation to content
- **Better reliability** with multiple launch methods and proper error handling
- **Tag selection now available** for servers with any number of tags (including just one)

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` - Fixed getEmbyPlayUrl() and enhanced tryEmbyPlayback() with deep link support
- `tv/src/main/java/ca/devmesh/seerrtv/ui/RequestModal.kt` - Fixed tag visibility condition to support single-tag servers

---

## 0.25.13

### Major Features

#### Enhanced Emby Playback System
- **CRITICAL IMPROVEMENT: Dual Emby app support** - now supports both Emby Android TV and regular Emby Android apps with intelligent fallback
- **Emby Android TV app support** - uses explicit `StartupActivity` launch with proper server context for direct media navigation
- **Emby Android app deep link support** - implements official `emby://items/{SERVER_ID}/{ITEM_ID}` URI scheme for seamless media playback
- **Smart server ID extraction** - automatically extracts and passes server ID from media URLs to maintain authentication context
- **Comprehensive fallback chain** - tries Android TV app first, then falls back to regular Android app with deep links

### Bug Fixes

#### ConfigScreen Focus Management
- **FIXED: D-pad navigation not working** when navigating from MainScreen → SettingsMenu → EDIT API
- **Enhanced focus management** - replaced arbitrary delays with proper Compose focus lifecycle handling
- **Improved focus request timing** - uses `withFrameMillis` to ensure composition and layout completion before requesting focus
- **Better error handling** - includes retry logic for focus requests with proper exception handling
- **State-based interaction control** - only enables interactions after focus is successfully received

#### MainActivity Key Event Handling
- **Fixed DpadController conflicts** - screens using native Compose focus (config, splash) now bypass DpadController
- **Improved key event routing** - prevents DpadController from intercepting events on screens that handle their own focus
- **Enhanced debugging** - added logging to track when DpadController is bypassed for specific routes

#### SettingsMenu Navigation
- **Streamlined config navigation** - removed unnecessary delays when navigating to ConfigScreen
- **Immediate navigation** - ConfigScreen now handles its own focus management without external delays
- **Cleaner state management** - proper submenu closure before navigation

### Technical Improvements

#### Emby Integration Architecture
- **Dual-launch strategy** - Android TV app uses explicit activity launch, regular app uses deep link scheme
- **Server context preservation** - extracts and passes server ID to maintain user session context
- **Enhanced error handling** - comprehensive logging and fallback mechanisms for both app types
- **User guidance integration** - provides helpful messages about Emby auto-login configuration

#### Focus Management Enhancements
- **Native Compose focus support** - proper integration with Compose's focus system for config and splash screens
- **Lifecycle-aware focus requests** - ensures focus is requested at the right time in the composition lifecycle
- **Robust error recovery** - retry mechanisms for failed focus requests with graceful degradation

#### Code Quality Improvements
- **Removed arbitrary delays** - replaced timing-based approaches with state-based focus management
- **Enhanced logging** - comprehensive debug logging for troubleshooting focus and playback issues
- **Better separation of concerns** - clear distinction between DpadController and native Compose focus handling

### User Impact
- **Seamless Emby playback** - works with both Android TV and regular Android Emby apps
- **Reliable config screen navigation** - D-pad navigation works consistently from all entry points
- **Better user experience** - eliminates focus issues and provides clear feedback for configuration steps
- **Universal Emby support** - users can play media regardless of which Emby app they have installed

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` - Enhanced Emby playback with dual app support and deep linking
- `tv/src/main/java/ca/devmesh/seerrtv/ui/ConfigScreen.kt` - Improved focus management with lifecycle-aware focus requests
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Added DpadController bypass for native Compose focus screens
- `tv/src/main/java/ca/devmesh/seerrtv/ui/SettingsMenu.kt` - Streamlined config navigation without delays

---

## 0.25.12

### Bug Fixes

#### Emby Playback - Regular Android App Support
- **CRITICAL FIX: Regular Emby Android app now launches correctly** - fixed playback failure when only the regular Emby app is installed
- **Removed incorrect CATEGORY_LEANBACK_LAUNCHER** - this Android TV-specific category was preventing the regular Emby app from launching
- **Enhanced dual-app compatibility** - Android TV version (`tv.emby.embyatv`) uses LEANBACK category, regular app (`com.mb.android`) does not
- **Improved fallback behavior** - when Android TV app fails, regular app now launches successfully without conflicts

### Technical Improvements
- **Fixed intent configuration** - removed `addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)` from regular Emby Android app intent
- **Maintained TV app support** - Android TV version still uses proper LEANBACK_LAUNCHER category
- **Better error handling** - proper fallback chain ensures users can play media regardless of which Emby app they have installed

### User Impact
- Users with only the regular Emby for Android app installed can now successfully play media
- Users with both apps installed experience no changes (TV app is still preferred)
- Eliminates "no media player found" errors for regular Emby app users

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` - Fixed `tryEmbyPlayback()` function intent configuration

---

## 0.25.11

### Bug Fixes

#### Emby Playback
- **CRITICAL FIX: Emby playback now working** - resolved "no media player app found" error for Emby users
- **Updated intent format** - now uses the same proven approach as Jellyfin (plain itemId with setClassName)
- **Multi-app support** - tries both Emby for Android TV (`tv.emby.embyatv`) and regular Emby app (`com.mb.android`)
- **Enhanced compatibility** - Android TV app is tried first, with regular app as fallback for broader device support

### Technical Improvements
- **Removed broken deep link format** - eliminated `embyatv://tv.emby.embyatv/direct/$itemId` URI scheme
- **Adopted Jellyfin-style intent** - uses plain `itemId.toUri()` as data with proper activity targeting
- **Added `putExtra("source", 30)`** - matches working Jellyfin implementation
- **Enhanced error handling** - better logging and fallback attempts for both Emby packages

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` - Rewrote `tryEmbyPlayback()` function

---

## 0.25.10

### Bug Fixes

#### MainScreen Navigation
- **Fixed crash on empty category lists** - prevented IllegalArgumentException when coercing index to invalid range
- **Added safety check** - ensures maxIndex is at least 0 before calling coerceIn to handle empty data gracefully

### Technical Improvements
- **Enhanced error handling** in MainScreen category navigation with proper bounds checking

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MainScreen.kt` - Fixed empty list crash in updateSelectedIndex

---

## 0.25.9

### Major Features

#### Fixed Emby Media Server Detection
- **CRITICAL FIX**: Discovered Jellyseerr returns `mediaServerType: 3` for Emby (not type 2)
- **Added proper Emby detection** - app now correctly handles type 3 from Jellyseerr API
- **Immediate Emby support** - Emby users now see correct "Play on Emby" button from first launch
- **Removed unnecessary complexity** - eliminated JELLYFIN_OR_EMBY enum and auth type checking
- **Simplified detection logic** - clean switch statement: 1=Plex, 2=Jellyfin, 3=Emby

### Bug Fixes

#### Media Server Detection
- **Fixed Emby not being detected** - app was treating `mediaServerType: 3` as unknown
- **Removed JELLYFIN_OR_EMBY fallback type** - not needed with correct API mapping
- **Cleaned up detection code** - removed authentication type checking logic
- **Fixed Play button text** - Emby users no longer see "No media player found" message

### Technical Improvements
- **Simplified SeerrApiService.detectMediaServerType()** to handle types 1, 2, and 3 directly
- **Removed unnecessary enum value** from MediaServerType
- **Cleaned up switch statements** in MainActivity, MediaDetails, and ActionButtons
- **Reduced code complexity** with straightforward API value mapping

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` - Added case for mediaServerType: 3 (Emby)
- `tv/src/main/java/ca/devmesh/seerrtv/model/CommonModels.kt` - Removed JELLYFIN_OR_EMBY enum
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Removed JELLYFIN_OR_EMBY case
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` - Removed JELLYFIN_OR_EMBY playback logic
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/ActionButtons.kt` - Removed JELLYFIN_OR_EMBY button text case
- `_ANALYSIS/EmbyJellyfinDetection.md` - Updated with final solution

---

## 0.25.8

### Major Features

#### Enhanced Emby/Jellyfin Media Server Detection
- **Smart media server detection** with automatic learning capability for API Key authentication users
- **Ambiguous type handling** with new JELLYFIN_OR_EMBY media server type for uncertain configurations
- **Persistent detection memory** that remembers the correct media server type after first successful playback
- **Splash screen feedback** showing detected media server type during app startup
- **Fallback playback support** that tries alternative players if the first attempt fails

### Bug Fixes

#### Play Button Issues
- **Fixed "No media player app found" error** appearing as button text for Emby users with API Key authentication
- **Fixed missing media server detection** - detection now runs on every app startup instead of relying on cached values
- **Fixed button text display** for ambiguous media server types (JELLYFIN_OR_EMBY)
- **Enhanced error handling** with more accurate error messages when playback fails

#### Media Server Detection
- **Improved type detection logic** to properly handle Emby vs Jellyfin when authentication type is API Key or Local User
- **Added detection persistence** so the app remembers which player worked after the first successful playback attempt
- **Enhanced Jellyseerr integration** to properly detect media server type from API responses
- **Better authentication type handling** for distinguishing between confirmed and ambiguous media server types

### Technical Improvements

#### Detection System Architecture
- **Added MediaServerType.JELLYFIN_OR_EMBY** enum value for ambiguous type scenarios
- **Implemented SharedPreferences storage** for detected media server type with save/get/clear methods
- **Enhanced SeerrApiService.detectMediaServerType()** with comprehensive detection logic and fallback handling
- **Added detection call to MainActivity.validateConfiguration()** ensuring detection runs on every startup

#### Playback Logic Enhancement
- **Smart fallback system** that tries alternative players when the primary player fails
- **Automatic type learning** that saves the working media server type after successful playback
- **Comprehensive logging** throughout the detection and playback process for easier debugging
- **Improved error messages** with generic messaging for Jellyfin/Emby cases

#### UI/UX Improvements
- **Splash screen media server messages** showing detection results during startup:
  - "Plex media server detected" (green) for confirmed Plex
  - "Jellyfin media server detected" (green) for confirmed Jellyfin
  - "Emby media server detected" (green) for confirmed Emby
  - "Jellyfin or Emby detected (will auto-detect on first playback)" (yellow) for ambiguous type
  - "No media server configured" (warning) when not configured
- **Proper Play button text** for all media server type scenarios
- **Enhanced user feedback** throughout the detection and playback process

### Files Modified
- `tv/src/main/java/ca/devmesh/seerrtv/model/CommonModels.kt` - Added JELLYFIN_OR_EMBY enum
- `tv/src/main/java/ca/devmesh/seerrtv/util/SharedPreferencesUtil.kt` - Added detection persistence methods
- `tv/src/main/java/ca/devmesh/seerrtv/data/SeerrApiService.kt` - Enhanced detection logic
- `tv/src/main/java/ca/devmesh/seerrtv/MainActivity.kt` - Added detection call and splash screen feedback
- `tv/src/main/java/ca/devmesh/seerrtv/ui/MediaDetails.kt` - Improved playback logic with fallbacks
- `tv/src/main/java/ca/devmesh/seerrtv/ui/components/ActionButtons.kt` - Fixed button text for ambiguous type
- `_ANALYSIS/EmbyJellyfinDetection.md` - Comprehensive requirements and implementation documentation

---

## 0.25.7

### Major Features

#### Emby Media Server Support
- **Added Emby as a new media server type** allowing users to play content directly from Emby servers
- **Enhanced media server detection** to differentiate between Emby and Jellyfin based on user authentication type
- **Emby playback integration** with proper Android TV app launching using `embyatv://` URI scheme
- **Comprehensive error handling** with localized error messages for Emby app not found scenarios
- **Fallback support** for Emby in NOT_CONFIGURED mode alongside Plex and Jellyfin

### Technical Improvements

#### Media Server Detection Enhancement
- **Smart server type detection** using authentication type to distinguish Emby from Jellyfin (both return `mediaServerType: 2`)
- **Hybrid detection approach** combining server API response with user authentication method
- **Enhanced SeerrApiService** with improved media server type mapping logic
- **Updated MediaServerType enum** to include EMBY as a distinct server type

#### UI/UX Enhancements
- **Updated MediaDetails screen** with Emby playback support and proper intent handling
- **Enhanced ActionButtons component** to display "Play on Emby" text when Emby is selected
- **Improved SettingsMenu** to properly display Emby as a configured media server type
- **Consistent error messaging** across all media server types with proper localization

### Bug Fixes
- **Fixed media server type detection** to properly handle Emby authentication alongside Jellyfin
- **Enhanced playback logic** to support Emby's custom URI scheme (`embyatv://tv.emby.embyatv/direct/{itemId}`)
- **Improved fallback behavior** when no specific media server is configured
- **Added safety checks in EnhancedMediaCarousel** to prevent IndexOutOfBoundsException
- **Adjusted scrolling behavior in MediaDetails** to maintain visibility of action buttons

---

## 0.25.6

### Major Features

#### Sonarr Lookup System for TV Series
- **Series matching** for TV requests when TVDB ID is missing
- **Interactive series selection** with poster images and detailed information
- **D-pad navigation** through lookup results with focus management
- **Smart fallback handling** when automatic matching fails
- **Seamless integration** with existing request modal workflow

#### Tag Support for Request Categorization
- **Tag selection interface** in request modal for better organization
- **Multi-tag support** with checkbox-based selection
- **Server-specific tags** from Sonarr and Radarr configurations
- **Default tag behavior** matching Jellyseerr conventions (no tags selected by default)
- **Enhanced request payload** including selected tag IDs

#### Standardized ActionButton Component
- **Unified button styling** across the entire application
- **Consistent dimensions and behavior** for TV navigation
- **Focus management integration** with D-pad navigation system
- **Reusable component architecture** for better maintainability

### Technical Improvements

#### Ratings System Optimization
- **404 response caching** to prevent repeated failed requests for media without ratings
- **Intelligent cache management** with no-ratings tracking system
- **Polling optimization** to use cached ratings data during media details updates
- **Memory efficiency** with automatic cleanup of tracking data
- **Enhanced error handling** for ratings API failures

#### API Service Enhancements
- **Sonarr lookup endpoint** integration for series matching
- **Extended data models** for Sonarr lookup results with comprehensive metadata
- **Improved error handling** with status code preservation in API results
- **Enhanced request body support** for tag inclusion in media requests

#### UI/UX Improvements
- **Enhanced scrolling behavior** in all request modal submenus
- **Improved focus management** with better scroll-to-focus functionality
- **Visual consistency** across tag, quality profile, and root folder selections
- **Better error states** with user-friendly messages and recovery options
- **Optimized list rendering** with LazyColumn performance improvements

### Bug Fixes

#### Request Modal Enhancements
- **Fixed tag integration** in request payload construction
- **Improved server switching** with proper tag data updates
- **Enhanced season selection** with better visual hierarchy
- **Fixed focus restoration** after modal interactions

#### Performance Optimizations
- **Reduced API calls** during media details polling by using cached ratings
- **Improved memory usage** with better cache management
- **Enhanced scrolling performance** in long lists
- **Optimized component rendering** with reduced recompositions

### Internationalization
- **Added new string resources** for Sonarr lookup functionality
- **Enhanced tag-related translations** across all supported languages
- **Improved error message localization** for better user experience

---

## 0.25.5

### Bug Fixes

#### Media Details Performance and Architecture
- **Fixed excessive API calls and polling conflicts** by implementing proper request deduplication and cooldown mechanisms
- **Enhanced caching system** with improved cache management and reduced redundant network requests
- **Optimized media details polling** with better lifecycle management and reduced frequency (15s/30s intervals)
- **Fixed race conditions** in media details fetching with mutex-based synchronization
- **Improved ratings API integration** with caching to prevent duplicate requests

#### UI/UX Improvements
- **Reduced instruction count** by removing excessive debug logging throughout MediaDetails screen
- **Enhanced component architecture** by extracting action buttons, carousels, and content layout into separate components
- **Improved focus management** with dedicated FocusArea constants and better state organization
- **Streamlined MediaDownloadStatus component** to use shared state instead of duplicate orchestration
- **Better error handling** for API failures with graceful degradation

#### State Management Enhancements
- **Centralized MediaDetailsStateManager** for better state organization and reduced recomposition
- **Improved polling coordination** between different components to prevent conflicts
- **Enhanced cache cleanup** with automatic expiration and memory management
- **Better lifecycle handling** for polling to prevent unnecessary start/stop cycles

### Technical Improvements

#### Architecture Refactoring
- **Modularized MediaDetails screen** into focused components (ActionButtons, Carousels, ContentLayout)
- **Extracted FocusArea constants** into dedicated state management file
- **Improved component separation** for better maintainability and testability
- **Enhanced state sharing** between components to reduce duplication

#### Performance Optimizations
- **Reduced API call frequency** with intelligent caching and cooldown mechanisms
- **Improved memory usage** with better cache management and cleanup
- **Enhanced polling efficiency** with proper job tracking and lifecycle management
- **Optimized component rendering** by reducing unnecessary recompositions

---

## 0.25.4

### Bug Fixes

#### Issue Modal Navigation and Focus Management
- **Fixed focus restoration after IME keyboard closes** in AddCommentModal and IssueReportModal
- **Enhanced D-pad navigation** in issue modals with proper focus state preservation
- **Improved text input handling** with keyboard trigger system for consistent focus management
- **Fixed modal scrolling** to top when navigating to "None" option in AddCommentModal
- **Enhanced submit button validation** with proper precanned issue checking and user feedback

#### Media Details Auto-Refresh
- **Fixed polling state synchronization** by ensuring single ViewModel instance across components
- **Enhanced auto-refresh behavior** to pause during issue modal interactions and resume after closing
- **Improved data freshness** with forced refresh when opening Issue Details modal
- **Fixed focus restoration** after IME Done/Back actions in text fields

#### Navigation Improvements
- **Enhanced up-navigation** from common issues section back to issue type selection
- **Fixed Cancel to Submit button navigation** in IssueReportModal
- **Improved scroll positioning** for better focus visibility in modal lists

### Technical Improvements

#### Architecture Enhancements
- **Unified ViewModel usage** to prevent multiple SeerrViewModel instances and ensure state consistency
- **Enhanced focus management** with explicit controller state updates after IME interactions
- **Improved modal lifecycle handling** with proper focus restoration and state management
- **Better error handling** for form validation with user-friendly feedback messages

#### UI/UX Enhancements
- **Consistent focus behavior** across all issue-related modals
- **Improved keyboard interaction** with proper IME handling and focus restoration
- **Enhanced navigation flow** with better button state management and validation
- **Better visual feedback** for form validation errors and user actions

---

## 0.25.2

### Bug Fixes

#### Issue Modal Navigation
- **Fixed device-specific BACK button handling** in issue reporting and management modals
- **Resolved Chromecast compatibility issue** - BACK button now works consistently on physical devices
- **Enhanced key event handling** - issue modals now explicitly intercept BACK key events in onKeyEvent (matching RequestModal pattern)
- **Improved device compatibility** - ensures BACK button works consistently across emulator and physical devices
- **Nested modal behavior corrected** - BACK now closes only the top-most modal (e.g., Add Comment) without closing the underlying Issue Details or returning to Media Details
- **Prevented cascading close** from nested modals by tracking child Back events and ignoring parent Back within a short window

### Technical Improvements

#### Modal Event Handling
- **Enhanced key event handling** - issue modals now explicitly intercept BACK key events in onKeyEvent (matching RequestModal pattern)
- **Improved device compatibility** - ensures BACK button works consistently across emulator and physical devices
- **Maintained dual handling** - both BackHandler and explicit key event handling for maximum compatibility
- **Global back suppression** in `MediaDetails` while modals are visible and for 600ms after a modal Back/close to avoid unintended navigation
- **Explicit Back KeyDown/KeyUp consumption** in `AddCommentModal`, `IssueDetailsModal`, and `IssueReportModal` to prevent bubbling
- **Parent notification on child Back** (`AddCommentModal` → `IssueDetailsModal`) to avoid double-close
- **Minor compile fix**: added missing key input imports in `IssueReportModal`

#### Requests
- **4K request flow fixed**: correctly routes tier-specific server selection and prevents fallback to regular tier when 4K is available
- **Auto-submit guard improved**: avoids duplicate submissions and ensures direct submit respects selected tier and server

#### UI/UX
- **Tag icon rendering fixed**: corrected icon alignment/visibility in tag chips and ensured proper focus highlight
- **Minor visual polish** across request/action buttons for consistent focus borders

---

## 0.25.1

### Bug Fixes

#### Issue Modal Navigation
- **Fixed BACK button functionality** in issue reporting and management modals
- **Resolved modal focus conflicts** between MediaDetails DpadController and issue modal BackHandlers
- **Improved modal independence** - issue modals now handle their own BACK button events properly
- **Enhanced user experience** for issue reporting workflow with working cancel/back navigation

### Technical Improvements

#### Modal Event Handling
- **Separated BACK button handling** between main screen and modal overlays
- **Removed interference** from parent screen's DpadController for modal-specific events
- **Maintained proper debouncing** (500ms) for modal BACK button events
- **Preserved existing functionality** for main MediaDetails screen BACK navigation

---

## 0.25.0

### Major Features

#### Issue Reporting and Management System
- **Complete issue reporting system** for media quality and playback problems
- **Issue creation workflow** with categorized issue types (Video, Audio, Subtitle, Other)
- **Precanned issue descriptions** for common problems with customizable options
- **Issue details modal** for viewing and managing existing issues
- **Comment system** for issue discussions and updates
- **Season/episode selection** for TV series issue reporting
- **Issue status tracking** (Open, Resolved) with visual indicators

#### Enhanced Media Details Integration
- **Issue button integration** in media details screen with smart visibility
- **Issue count indicators** showing number of reported issues per media
- **Seamless navigation** between media details and issue management

### UI/UX

#### Issue Reporting Interface
- **Comprehensive issue report modal** with intuitive D-pad navigation
- **Categorized issue selection** with radio button interface for TV users
- **Custom description support** with text input for detailed issue reporting
- **Season/episode picker** for TV series with increment/decrement controls
- **Smart form validation** ensuring meaningful issue descriptions

#### Issue Management Interface
- **Issue list view** with status badges and metadata display
- **Comment threading** showing issue history and discussions
- **Issue status indicators** with color-coded badges (Open/Resolved)
- **User attribution** showing who reported and commented on issues
- **Auto-updating timestamps** for issue and comment timestamps

#### Enhanced Action Buttons
- **Issue reporting buttons** integrated into media action button system
- **Smart button visibility** based on media availability and existing issues
- **Dual-tier support** for HD and 4K issue reporting
- **Visual status indicators** for issue presence and count

### API/Models

#### Issue Data Models
- **Comprehensive issue models** with full serialization support
- **Issue type enumeration** (Video, Audio, Subtitle, Other)
- **Issue status tracking** with proper state management
- **Comment system models** for issue discussions
- **User attribution models** for issue ownership and modification tracking

#### API Integration
- **Issue creation endpoints** with proper request/response handling
- **Comment management** with add comment functionality
- **Issue repository pattern** for clean data access
- **Error handling** with proper API result types

### Technical Improvements

#### Architecture Enhancements
- **IssueViewModel** for centralized issue state management
- **Modal management system** with proper focus handling
- **Focus management utilities** for D-pad navigation
- **Refresh management** for data synchronization after issue operations

#### Component Architecture
- **Modular UI components** for issue reporting and management
- **Reusable action buttons** with enhanced functionality
- **Carousel components** for related media and person displays
- **Media information components** with status integration

#### Navigation and Focus
- **Enhanced D-pad navigation** throughout issue management flow
- **Focus state management** with proper restoration
- **Modal overlay system** with z-index management
- **Back button handling** with debouncing for TV interface

### Bug Fixes

#### UI/UX Improvements
- **Fixed focus management** in modal overlays
- **Improved navigation flow** between issue creation and management
- **Enhanced error handling** for API failures
- **Better state management** for complex modal interactions

---

## 0.24.3

### Major Features
- Introduced a centralized navigation/focus system for Android TV:
  - `NavigationCoordinator` as the single source of truth for route changes, back-stack entry processing, and back debouncing.
  - App-wide `AppFocusManager` and a configurable `DpadController` with screen-specific DPAD configs (`ScreenDpadConfigs`).
  - Persistent, always-on `MainTopBar` with its own `TopBarController` handling D-pad and actions.

### UI/UX
- Persistent top bar shown across `main`, `search`, `mediaDiscovery`, `details`, and `person` routes with Search/Settings indicators and clock.
- Settings Menu:
  - Added “Check for Update” entry for direct flavor, with dialog when an update is available; otherwise shows a toast.
  - Debounced Back handling and improved z-order so it overlays content/top bar reliably.
  - Clear version display (`BuildConfig.VERSION_NAME`) and streamlined submenus.
- Media Discovery:
  - More robust grid state restore when returning from details; improved backdrop and loading visuals.
  - Smoother pagination: earlier “near bottom” detection and consistent loading row.
  - Search bar interactions refined for DPAD and IME handoff.
- Person screen:
  - Focus-aware sections (Top/Read More/Known For/Crew) integrated with global focus; backdrop cycles when idle and follows selection when focused.
- Media carousels:
  - `EnhancedMediaCarousel` scrolling made more resilient with debouncing and emergency positioning to keep the selected item visible.
- Media cards:
  - Improved badges/status icons; pending/available state derived from regular and 4K status.

### API/Models
- Sonarr models extended: servers now include tags, optional language profiles, and richer server info (`SonarrServerInfo`).

### Startup / Updates
- Direct flavor: splash checks for updates before config/auth steps; unified loading step feedback maintained.

### Technical
- Centralized DPAD registration per screen; screens save/restore focus and DPAD state via coordinator.
- `ScrollPositionManager` reworked: simplified locking, direction tracking, and periodic cleanup job.
- Project-wide Kotlin/Compose plugin alignment maintained (Kotlin 2.1.0 toolchain).

---
## 0.24.2

### Startup / Configuration
- Sonarr/Radarr loading at startup now shows explicit errors when configuration calls fail (HTTP 4xx/5xx), instead of reporting "Not configured".
- "Not configured" is only shown for successful calls returning an empty list (HTTP 200 with no servers).
- Startup sequence remains blocking: each step waits/timeout-completes before proceeding, reducing misleading splash messages.

### Requests / API Alignment
- Movie requests: removed redundant `tmdbId` field; `mediaId` continues to carry the TMDB id.
- TV requests: include `tvdbId` when available (alongside `mediaId`=TMDB) to improve Sonarr mapping and avoid backend mis-resolution.

### UI/UX
- Request Action Modal: moved season chips below the media status to prevent cramped layout; disabled chip text wrapping so season tags like `S5` never split across lines.

### Minor
- Avoid token refresh while splash/update check is active to prevent interference during startup.

---
## 0.24.1

### Major Features

#### Media Details Screen Overhaul
- **Complete UI/UX redesign** of the Media Details screen with improved layout and navigation
- **Enhanced action button system** with better focus management and D-pad navigation
- **Improved request flow** with separate HD/4K request options and management capabilities
- **Better visual hierarchy** with reorganized content sections and improved spacing
- **Streamlined focus areas** with dedicated constants for different UI elements

#### Automatic Media Details Polling
- **Real-time updates** for media details when downloads are in progress
- **Smart polling intervals** (10s when downloading, 20s when idle)
- **Automatic failure handling** with retry logic and graceful degradation
- **Performance optimizations** to prevent excessive API calls

#### Enhanced Ratings System
- **Improved ratings API integration** with proper endpoint handling for movies vs TV shows
- **Extended ratings models** supporting both combined and flat response formats
- **Better Rotten Tomatoes integration** with comprehensive rating data structure

### Technical Improvements

#### Architecture Changes
- **Removed MediaDetailsDownloadViewModel** - functionality consolidated into SeerrViewModel
- **Enhanced SeerrViewModel** with polling capabilities and improved state management
- **Updated dependency injection** with proper Hilt navigation compose integration
- **Improved API service** with better error handling and endpoint management

#### Dependencies Updated
- **Kotlin**: 2.2.0 → 2.2.20
- **Compose BOM**: 2025.08.01 → 2025.09.00
- **Hilt Navigation Compose**: 1.2.0 → 1.3.0
- **Navigation Compose**: 2.9.3 → 2.9.4
- **Ktor**: 3.2.3 → 3.3.0
- **Activity Compose**: 1.10.1 → 1.11.0
- **Foundation**: 1.9.0 → 1.9.1
- **UI**: 1.9.0 → 1.9.1

#### Code Quality
- **Improved focus management** with better D-pad navigation support
- **Enhanced error handling** throughout the application
- **Better state management** with proper lifecycle handling
- **Code cleanup** and removal of unused functionality

### UI/UX Improvements

#### Request Management
- **Simplified request action modal** with removed "Request More" functionality
- **Better request status display** with improved visual feedback
- **Enhanced download status indicators** with clearer progress representation

#### Navigation Enhancements
- **Improved focus areas** with dedicated constants for different UI sections
- **Better D-pad navigation** throughout the application
- **Enhanced accessibility** for Android TV users

#### Media Information Display
- **Enhanced media info table** with additional metadata support
- **Improved person screen** with better layout and information display
- **Better media discovery** with enhanced filtering and display options

### Configuration and Setup

#### Development Environment
- **Updated code style configuration** for consistent formatting
- **Enhanced project structure** with better organization
- **Improved build configuration** with updated version codes

#### Documentation
- **Comprehensive requirements analysis** with detailed feature specifications
- **Added TODO tracking** with prioritized development roadmap
- **Enhanced project documentation** with better organization

### Bug Fixes

#### API Integration
- **Fixed ratings endpoint handling** for different media types
- **Improved error handling** for network requests
- **Better timeout management** for API calls

#### UI Issues
- **Fixed focus management** issues in various screens
- **Resolved navigation problems** in media details
- **Improved state consistency** across different UI components

### Removed Features

#### Deprecated Functionality
- **Removed MediaDetailsDownloadViewModel** - functionality moved to SeerrViewModel
- **Removed "Request More" button** from request action modal
- **Cleaned up unused code** and deprecated methods

### Version Information

- **Version Code**: 82 → 83
- **Version Name**: 0.24.0 → 0.24.1
- **Target SDK**: 36
- **Minimum SDK**: 25