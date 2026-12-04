# Changelog

Every Minim release, newest first. Download any of them from the [Releases](https://github.com/UniquelyGaurab/minim/releases) page.

## 7.5.0 (2026-12-04)

Drift, Smart Shuffle, UI refresh across Now Playing, Lyrics, Up Next, Gemini, and Tapes.

**UI & Experience**
- **Now Playing spacing:** Balanced vertical breathing room across artwork, synced lyrics, title, controls, and bottom pills
- **Up Next & Drift:** Added a live Drift toggle in Up Next plus a Minim Fermata footer card with Tune vibe and Refresh picks
- **Full Screen Lyrics:** Grouped Share and Translate into a clean top-right hairline capsule
- **Gemini Chat:** Refreshed with an editorial greeting, 2x2 prompt cards, a Now Playing mini-card, and a unified pill input bar
- **Artist & Tapes:** Aligned Artist Like/Shuffle buttons and switched Tapes' New to You tab to horizontal shelves
- **Stats:** Added an expandable note explaining our first full Yearly Reprised arrives in 2027 (use All time for 2026 stats)

**Drift & Smart Shuffle**

**Drift**
- **One tap on Home.** The new Drift pill under Search starts an endless radio from your own listening. No song to pick first. Now Playing says "You're listening to Drift"
- **No fixed queue.** Drift chooses the next song as the current one nears its end, and Up Next only shows the next one or two. The next song's stream is fetched early so the change stays smooth
- **It listens.** Skip a song in its first 30 seconds and Drift steers away from that song, its artist and songs like it. Play songs through, replay them or heart them and it leans in. It also knows who you play at 2 AM and who you play at 5 PM
- **Comfort to Explore.** One dial for familiar favourites vs. new finds, in Now Playing's ⋯ menu while Drift plays (or tap the Drift pill again). It's remembered, and starts in the middle
- **No loops.** A song you heard recently stays out (your last 50 Drift songs, and anything you heard in the last 3 hours), and the same artist waits at least four songs while anyone else fits
- **Offline:** with no connection, Drift plays only your saved-offline songs
- Hidden songs never play, and Tapes stay out
- **On your phone only.** Songs come from your library, likes and history plus YouTube Music's related songs, and Fermata ranks them on the phone. Drift plays are logged with their own "drift" source

**Smart Shuffle**
- Long-press a playlist's Shuffle button to choose Smart Shuffle (remembered). It plays songs you haven't heard in a while sooner, keeps the same artist apart and gives your favourites a light nudge
- It only changes the order: it never adds a song or leaves one out. Plain Shuffle is one long-press away

**Build**
- **New toolchain** (the one Google AI Studio uses): Gradle 9.3.1, Android Gradle Plugin 9.1.1 with built-in Kotlin 2.2.10, still JDK 17. Fermata moved to the same versions. Same package, signing key and update path
- R8 keep rules keep their AGP 8 meaning (`android.r8.strictFullModeForKeepRules=false`), plus keep rules for Room's and WorkManager's reflectively made classes
- **AI Studio can't change the toolchain any more.** Its syncs keep dev's Gradle wrapper (and `gradlew`'s executable bit), plugin versions, settings, `gradle.properties` and Fermata, and the Safety check fails a pull request that changes them
- GitHub Actions moved to checkout v5, setup-java v5, setup-gradle v5, upload-artifact v6 and setup-python v6 (off Node 20)

## 7.0.0 (2026-11-18)

Minim V7: a new Stats tab, Reprise stories for your day, week and month, the Haze theme, redesigned playlists, search filters and animated lyrics cards. This covers everything since 6.6.0, including the 6.7.0, 6.8.0 and 6.9.0 test builds (their notes are below).

**Stats, all new**
- **Today, Week, Month and All time pills,** each with a hero total, bars, Top 5 songs, artists (with real photos) and channels, and insights. Switching pills is instant
- **A month heatmap** you can swipe, with day numbers, today outlined and future days faint. Tap a day to open its Daily Reprise
- **Readable times:** "45 min", "2 hr 15 min", "142 hrs"

**Reprise (Recap is now Reprise)**
- **Daily, Weekly and Monthly stories** with your top song playing behind them. The Weekly Reprise covers Sunday to Saturday and is out Sunday at 8 AM; the Monthly one is out at 6 PM on the last day, with a teaser counting down in the last week. Each has its own pop-up, and the Week and Month pills take you back to the latest ones
- **Share any slide:** a share button at thumb height turns the slide into a clean 9:16 card in its finished state, with the day, week or month on top and "Shared by" and minim at the bottom. Share it or save it, and the story carries on
- **Save the month as a playlist**
- **Opens straight away:** pictures fill in as they arrive instead of holding up the first slide, and a Reprise that's slow to put together says so after 4 seconds instead of sitting on its loading screen
- Minutes only in Reprise ("4,380 minutes"), and "1 play" and "once" instead of "1 plays" and "1 times"

**Haze theme**
- **Settings > Theme is now Light, Dark or Haze.** Haze puts the playing song's cover, blurred, behind every screen, Now Playing, Up Next and the sheets included, and crossfades when the song changes
- **Text and icons go white or near-black** depending on the cover, and Dynamic/Default colours step aside while Haze is on

**Playlists, redesigned**
- **A cover header** with total time, Play, Shuffle, search inside the list and ⋯
- **Your own covers:** Auto, Mosaic, Type, Blur or a gallery photo cropped square, also on the Library tile
- **Hold and drag to reorder,** and sort by Custom, Recently added, Title or Artist without losing your own order
- Albums and Liked Songs get the cover header too

**Search filters**
- **All · Songs · Artists · Albums · Tapes** under the search bar once you type. Tapes searches regular YouTube, and a new search starts back on All

**Lyrics cards**
- **Animated cards:** the words fill in with the song, optionally with its sound, as Fit, 30s, 45s or 60s
- **One 4:5 card shape** with a tidy footer and minim in the bottom-right corner; only the line being sung is lit
- **A new share sheet** with a live preview, Static or Animated, Sound, Length, Lyrics and Background, plus Save to gallery

**Smoother**
- **The mini player slides up from the bottom and back down** when Settings opens and closes and when playback starts. Now Playing keeps its morph
- **Stats stays smooth:** past days are read once and kept, Fermata's history is read only for what's new, and Stats no longer works while it's hidden or while Now Playing closes

**Credits**
- **Settings > About** now reads "Designed by" with an Instagram logo and @uniquely.gaurab. Tap it to open the profile. "Built by Charlie (Sesame AI)" is unchanged

**Installs as an update** over 6.6.0 and older and keeps your library, likes, playlists, stats and settings. Minim Fermata is unchanged, and backups work as before.

## 6.9.0 (test builds, released as 7.0.0)

Build 78 makes Reprise and Stats fast. Every Reprise now opens without waiting on pictures: it no longer fetches each picture's colours one after another from the network before showing the first slide (a slow or stuck one kept the story on its loading screen for good); it waits a quarter of a second at most and fills them in as they arrive, and the loading screen now gives up after 4 seconds with a clear message instead of sitting there. Fermata's history is no longer decoded in full (10k+ events) on every pill and every Reprise, and no longer waits on Fermata's lock while it builds recommendations: only new events are read. The days before today are read once and kept, so a pill or a Reprise only reads today from the database, and the other pills load in the background when Stats opens, so switching pills shows them at once. The Monthly teaser stops ticking while Stats is off screen, and Stats catches up after Now Playing has finished closing instead of during it. Stats times now read "45 min", "2 hr 15 min" and "142 hrs"; Reprise shows minutes only ("4,380 minutes"), with long numbers shrinking to fit. Share cards keep the slides' rounded covers and round photos, and the share button sits higher, at thumb height. A hidden Performance screen (tap the version 7 times) showed load times and the Stats tab's dropped frames in the test build; it's switched off in 7.0.0.

Build 77 lets you share any Reprise slide. Every slide in the Daily, Weekly and Monthly stories has a small share button at the bottom: tap it and the story pauses while that slide becomes a clean 9:16 card, shown in its finished state (Guess with its answer, everything faded in), with the day, the week's dates or the month on top, and "Shared by" and "minim" at the bottom. Share it or save it to your gallery, then carry on with the story. The Weekly "Receipt" and Monthly "Calendar" cards are gone; Weekly and Monthly now end on a simple slide with "share this slide" (and Save as playlist for the month). The floating mini player now slides up from the bottom of the screen and back down off it, instead of popping in and out, when Settings or Now Playing opens and closes and when playback first starts. The Home pill is unchanged.

Build 76 fixes the Reprise story images: every song cover, artist photo and channel photo now loads through one path that fetches the next slides ahead, fills a slide in when its image arrives late, falls back to the song's own video frame when a cover link is broken, and only shows the letter when there's truly no photo. The top artist's and channel's photos are looked up when the story opens, so they're on their slides and the share card. Covers are no longer cut off when they grow (Guess) or on narrow screens, and they're decoded big enough to stay sharp. Weekly and Monthly Reprise now open at once: they're put together in the background when they drop, and when Stats or the Previews open, with their reads running side by side and their images fetched ahead. When one isn't ready yet, a soft breathing cover with "Spinning up your week…" or "Gathering your month…" shows instead of a wait. New Weekly "Receipt" card (a torn paper receipt on the blurred top cover: top 5 with times, subtotals, TOTAL, a barcode made from your week and a cheeky footer) and Monthly "Calendar" card (the month's name, its heatmap with day numbers, the top song and top artist). The Daily card is unchanged. Both are in the hidden Previews. Story lines now say "1 play" and "once" instead of "1 plays" and "1 times".

Build 75 finishes the revamp (part B): the Weekly Reprise (Sunday to Saturday, out Sunday at 8 AM) and the Monthly Reprise (out at 6 PM on the last day), with their own popups, the Monthly teaser card and its countdown in the last week of the month, the Saturday "lands tomorrow" line, a way back into the latest ones from the Week and Month pills, Save as playlist for the month, the "drops at 6" greeting, and hidden previews (tap the version 7 times). Top 5 artists and channels now show their real photos. Stats is smoother: its live refresh pauses while Now Playing or Settings covers it, updates the numbers in place instead of rebuilding the screen, and does its maths off the main thread.

Build 74 fixes the blank space under the Stats pills (the totals, bars, Top 5s and boxes now show) and adds day numbers to the heatmap, with today outlined and future days faint.

Part A of the Stats revamp: Today, Week, Month and All time pills with a hero total, bars, Top 5 songs, artists and channels, a month heatmap you can swipe, and insights. Tapping a day opens its Daily Reprise. "Recap" is now "Reprise", and the daily popup is gone. The Weekly and Monthly Reprise come in part B.

## 6.8.0 (test builds, released as 7.0.0)

Playlists get a cover, Play and Shuffle buttons, search, sorting and your own covers.

**A new playlist header**
- **A cover at the top:** a rounded square, the same shape as the Library tiles, with the title (still tap to rename) and subtitle under it. The colours still follow the song that's playing
- **Total time in the subtitle,** like "from YouTube · 25 songs · 1 hr 32 min"
- **Play, Shuffle, search and ⋯,** the same pills as the Artist page. Play plays the list as shown, Shuffle plays it in a random order
- **Search inside the list:** the search pill opens a field right in the header and filters by title and artist as you type
- **The header scrolls away with the songs**

**Your own covers (⋯ > Edit cover)**
- **Auto:** the first song's cover, like before
- **Mosaic:** the first four different covers in a 2 × 2 grid
- **Type:** a word or one emoji in Poppins bold, on a colour picked from the playlist's own covers. It stays fixed
- **Blur:** one of the playlist's covers, blurred, with the playlist's name on it
- **Gallery:** pick a photo with Android's photo picker and crop it square. Minim keeps its own small copy, so deleting the photo from your gallery doesn't break the cover. No new permission
- The Library tile shows the same cover. Covers stay on your phone; a shared link still opens with the auto cover

**Order and sorting**
- **Hold and drag a song to move it,** with the same feel as Up Next. The new order syncs to your other phones
- **Sort (in ⋯):** Custom, Recently added, Title or Artist. Your own order is kept, so you can always switch back to Custom
- **⋯ also holds** Save offline for every song and Delete (with its usual "Are you sure?" step)

**Albums and Liked Songs** get the cover header with Play, Shuffle and search. Liked Songs keeps its Songs, Tapes and Artists row.

**Haze theme (build 71)**
- **Settings > Theme is now Light, Dark or Haze.** Haze puts the playing song's cover, blurred, behind every screen, Now Playing and the sheets included. When the song changes, the background crossfades over half a second
- **Text and icons go white or near-black** depending on how bright the cover is, with a faint shade underneath so mid-tone covers stay readable. Cards and soft pills turn frosted, and the status and nav bar icons follow along
- **With nothing playing** it uses the last song you played, or the Dark look if there's none yet. Colours (Dynamic/Default) fades out under Haze and comes back as you left it

**Search filters and an Up Next fix (build 72)**
- **Filter pills under the search bar:** All · Songs · Artists · Albums · Tapes. All is the usual results; Songs, Artists and Albums search only that on YouTube Music, and Tapes searches YouTube videos. Switching pills is instant once each has loaded, and a new search starts back on All
- **Up Next on Haze:** the queue now sits on the blurred cover too, with frosted rows, instead of a flat colour

## 6.7.0 (test builds, released as 7.0.0)

Lyrics cards can now move, with the song playing under them.

**Animated lyrics cards**
- **A short video of the lines you picked:** the words fill in one by one, in time with the song, just like full-screen lyrics, in the cover's colours. 1080 × 1920, made on your phone
- **With the song:** turn Sound on and the video carries the exact part of the song under those lines, at its normal volume, with a short fade in and out. If the audio can't be fetched (offline, or blocked), you see "Couldn't get the audio" and can share without sound
- **Length: Fit, 30s, 45s or 60s.** Fit runs from the first picked line to the end of the last one, up to 30 seconds. 30s, 45s and 60s start at your first line and keep going like a small lyrics screen: the next lines scroll up inside the card and fill in with the song. The length includes the 1-second ending, and if the song ends sooner, the video ends with it
- **A quiet ending:** the last second fades to a small "minim" with "Shared by" your name under it, smaller and lighter. In a video your name only shows in that ending
- **Translations:** in Translation, each line lights up as a whole. In Both, the original fills word by word and its translation lights up with it
- **Needs synced lyrics.** For songs without timing, Animated is greyed out with a short note

**A new share sheet, everything in one place**
- **A live preview at the top.** For Animated it plays the actual video, with sound when Sound is on, while a ring shows the video being made
- **Style** (Static or Animated), **Sound** (On or Off, for Animated), **Length** (Fit, 30s, 45s or 60s, for Animated), **Lyrics** (Original, Translation or Both, when there's a translation) and **Background** (Cover colours or Blurred cover)
- **Share card, Link only and Save to gallery.** Saving goes to Pictures/Minim or Movies/Minim and needs no new permission
- **Minim remembers your last choices**

**Tidier cards**
- **One card shape, always 4:5:** the card is about 68% of the width with clear background on every side, whatever you share: static or animated, any length, one line or five, any lyrics mode or background. The lyrics sit in the middle of the card and only get smaller when they need to, never too small to read. If five long lines still don't fit, the card gets a little wider (still 4:5) instead of cutting any text. Static cards, animated cards, saved cards and the preview all match
- **A tidy footer at the bottom of the card,** with "minim" always in the bottom-right corner. On animated cards the cover, title and artist sit on the same row as minim. Static cards keep the cover row and put "Shared by" your name on minim's row, small and lighter. Long titles end with "…" before they reach minim
- **Only the line being sung is lit** on animated cards. When a line ends, it fades back to dim, its translation with it
- **Smaller text** (about 13% smaller) and **clear space between lines**, while the rows of one long line stay together. In Both, each translation sits right under its own line
- **Easier picking:** the lyric rows spread out a little while you pick lines, so a moving line is easier to tap

## 6.6.0 (2026-11-14)

Share songs, playlists and lyrics with your friends, as a Minim link and a card.

**Share links**
- **Minim links:** a song shares as `https://uniquelygaurab.github.io/m/s#…` and a playlist as `…/m/p#…`. Everything is packed into the link itself, after the `#`, so it never passes through a server. A song link is about 140 characters. A playlist link only holds the songs' IDs, so 5 songs come to about 130 characters and 100 songs to about 1,150. A link holds up to 100 songs, and a longer playlist asks "Share the first 100?"
- **Where to share:** the song menu, Share in Now Playing's menu (now a Minim link instead of a YouTube Music one), the new share button on the playlist screen, and Share when you hold a playlist. Sharing playlists didn't work before, and now it does
- **Your name:** if you've set a Profile name, the message reads "Gaurab shared Suroor on Minim" with the link. Without one, it reads "Listen to Suroor on Minim"

**Share cards**
- **Story-sized cards (9:16)** in the cover's colours: the big cover (four covers in a grid for a playlist), the title, the artist or number of songs, "Shared by" and the minim logo
- **Pick "Share with card" or "Link only"** each time you share

**"Shared with you"**
- **Tap a Minim link** and Minim opens with a pop-up showing the song or playlist, who shared it, and **Play** and **Save**. It works whether Minim was closed or already open
- **Play** plays the song with the usual radio after it, or queues the playlist. **Save** adds the song to Liked, or saves the playlist to your library. If you already have a playlist with that name, the copy is called "Name (2)"
- **Playlists look their songs up first.** You see the covers straight away and the names fill in. Play and Save wait until that's done. Songs that aren't available are left out. Offline or on a slow connection, you get "Couldn't reach YouTube" and a **Try again** button
- **A broken link** shows "This link didn't come through", and a link from a newer Minim says "Update Minim to open this"
- **If links open in the browser instead of Minim,** turn on "Open supported links" in Minim's app info, under "Open by default"

**Lyrics cards**
- **Share a few lines:** in full-screen lyrics, tap the new share button next to translate, or hold any line. Tap the line just above or below to add it, or tap a line at either end to drop it. You can pick up to 5 lines in a row, and a counter shows how many you have
- **The card** puts the lines big on a 9:16 card in the cover's colours, with a small cover, the title and artist, "Shared by" and the minim logo. If the song has a translation, pick **Original**, **Translation** or **Both** and watch the card change before you share
- **Starts at the line:** when the lyrics have timing, the pop-up says "Starts at 0:51" and **Play** starts the song right there. The lyrics themselves aren't in the link

**A web page for friends without Minim**
- **The same link opens a small web page** with the songs and covers, "Shared by", a Download button and, for a song, "Listen on YouTube Music". A shared lyrics link also shows the lines as a quote
- **"Listen on YouTube Music" starts from the beginning.** YouTube Music drops the start time, so only Minim jumps to the shared line
- **No tracking:** no analytics, no cookies and no ads. The link is read in your browser

**Installs as an update** over 6.5.0 and keeps your library, likes, playlists, stats and settings. Older links keep working.

## 6.5.0 (2026-11-13)

Recommendations from Minim Fermata, worked out on your phone, and backups that only add what's new. This covers everything since 6.0.0, including the 6.1.0, 6.1.1 and 6.2.0 test builds.

**Recommendations, on your phone**
- **Radio:** YouTube still picks the songs, and Minim Fermata puts them in your order. Songs and artists you like move up, songs you skip early move down, and a song you've skipped early twice in a row is left out until you play it again. Nothing you've heard in the last three hours comes back, unless the radio would otherwise run short
- **Discover:** new "Because you like" shelf for your top artist, "Forgotten favourites" for songs you loved but haven't played in a month, and "On repeat" now counts this week's plays. Mixes are put in your order too
- **Smarter skips:** a skip in the first 30 seconds (or the first fifth of a long song) pushes that song down, and counts in full instead of also counting as a short play. Skipping the same artist early three times within two weeks lowers the artist a little. Early skips never count towards On repeat or Forgotten favourites
- **"Not interested" with Undo:** it hides one song, not the whole artist, from Discover and the radio. The note has Undo, which brings the song back everywhere, your other phones included
- **Undoing an old like or "Not interested"** puts the song back where it would have been, instead of below songs you never liked
- **Clear history refreshes Discover straight away**
- **New listeners:** until you've played about 30 songs across 10 different ones, Discover and the radio work exactly as before
- **No waiting:** the order is worked out in the background. Discover and the radio show straight away, in the old order if Minim Fermata isn't ready yet. None of it uses the network

**Leaner backups**
- **Backups are about a third of the size or smaller:** the first backup writes your whole history once, and after that each backup only adds a small file with what's new. Backing up when you close the app writes about 1 KB instead of copying your whole history every time
- **Now and then Minim tidies the small files into one,** and only removes old files once the new one is safely written, so a backup is never lost if your phone dies halfway
- **Opening the app on a second phone is quicker:** it only reads the new files from your other phones
- **Your old backups still restore and merge.** The old files stay next to the new ones for about a day, until the new backup has its own restore point, then they're removed
- **6.0.0 can't read 6.5.0 backups,** so update every phone that shares a backup folder
- **Listening time is saved once a minute** while a song plays, and whenever you pause, skip, stop or leave the app, instead of every 5 seconds. Your listening minutes come out the same; if the app is killed you lose at most the last minute. Stats still updates every few seconds while it's open

**Look and feel**
- **The notice at the top of Settings** is now one line: "No accounts. No cloud. Nobody watching you skip the same song at 3am." Tap it to read why Google sign-in went and Minim went fully local, and tap again to fold it. It can't be closed any more, so the "Why there's no account" row under About is gone
- **Shorter backup counts:** Backup & restore shows "3.8K events" instead of "3785 events", then M and B for bigger numbers
- **Tapes captions start off:** tap CC on Now Playing to turn them on, and tap it again to turn them off. The CC button is faded while they're off, and your choice carries over to the next tape until Minim is closed. To see the captions full screen, tap the caption line

**Installs as an update** over 6.0.0 and the 6.1.0, 6.1.1 and 6.2.0 test builds, and keeps your library, likes, playlists, stats and settings.

## 6.0.0 (2026-11-12)

V6: no accounts, no Firebase and no data collection. Your library and history stay on your phone, kept by Minim Fermata. This covers everything since 5.9.1, including the 5.10.0 and 5.10.1 test builds.

**No accounts, nothing collected**
- **Google sign-in and Firebase are gone:** the sign-in, the cloud sync, App Check and all Firebase and Google sign-in code are removed from the app. Minim has no server of its own and collects nothing. The app is down to about 8 MB from 9.3 MB
- **Quiet sign-out on first launch:** Minim forgets the old sign-in and deletes Firebase's leftover files on the phone, without contacting the cloud. Your library isn't touched, and Minim never writes to the old cloud copy again
- **The "No more accounts" note** at the top of Settings explains what changed and why. Close it, and bring it back with "Why there's no account" under About
- **Gemini uses your own key:** lyrics translation, Gemini lyrics, the chat and the daily Search shelf need a free key from Google AI Studio. Without one, they show an Add your key button. Everything else works without a key

**Minim Fermata**
- **Minim Fermata is Minim's new on-device engine,** built from its own repo (minim-fermata) by Dev. It keeps your library and listening history as an on-device log, written together with everything the screens show, so closing the app mid-song can't leave them disagreeing. Your existing library is brought over once on first launch, and the 5.9.1 database is left untouched, so going back to 5.9.1 still works
- **Recommendations aren't on yet:** Discover and the radio queue work as before. Minim Fermata is the foundation for on-device recommendations that come next

**Backups and syncing phones**
- **Backups to a folder you pick,** in Settings → Backup & restore. Minim backs up your likes, playlists and listening history when you leave the app, once a day while charging, and when you tap Back up now. It only writes when something changed, and keeps the backup from the day before as "previous"
- **Merge on open:** opening Minim picks up the changes your other phones backed up to the same folder, without counting anything twice. Minim checks each phone's backup summary first and only reads the whole backup when there's something new
- **Restore:** pick any backup in the folder, from this phone or another one. It's merged into what's on the phone. A fresh install offers to restore once, and you can say no
- **Status line:** the line under Backup shows when the last backup ran, including the automatic ones, or why it failed. If another phone's backup couldn't be merged, or the folder couldn't be read, it says so
- **Phones agree on likes:** likes, "not interested" and playlist edits are ordered by Minim Fermata's log instead of each phone's clock, so a phone whose clock runs ahead can't win an older change. A like from 5.9.1 keeps the time you made it
- **Backups that always happen:** the open, close and startup backups and the one after a clear run as background work, so they still happen if you close the app straight away

**Profile and Settings**
- **Profile** at the top of Settings: your name and a round photo from the gallery or the camera (no camera permission needed). Your name is the one the Home greetings use, and the top bar shows your photo or your first letter. The photo stays on this phone and is left out of every backup
- **New Settings order:** Profile, the note, Backup & restore, then Look, Sound, Lyrics, Gestures, Gemini, Storage and About
- **Clear history** sits on its own at the bottom of Settings. It asks first, then removes your plays, stats and listening time from this phone, your backups and your other phones. Likes and playlists stay. If clearing fails, nothing is removed and a note says so

**Safer upgrades**
- **Going back and forth with 5.9.1:** coming back after using 5.9.1 keeps the plays, unlikes, removals and clears you made before. Copying the 5.9.1 database checks free space first and recovers if it's closed halfway
- **Low storage on upgrade:** if there isn't room to copy your 5.9.1 library, Minim says so once and tries again next time it opens
- **Installs as an update** over 5.9.1 and the 5.10.x test builds, and keeps your library, likes, playlists, stats and settings

## 5.9.1 (2026-11-11)

- Clearing your listening history now also clears the on-device event log, so nothing you cleared can come back later.

Download Minim-v5.9.1.apk from the release (Android 9 or newer). It installs over 5.9.0 and keeps your library, settings and account.

## 5.9.0 (2026-11-11)

- Groundwork for on-device backups and recommendations. Nothing changes yet.

## 5.8.6 (2026-11-10)

- **Tabs in Search:** Search now has the same top row as every other tab (minim, home, tapes, stats, library and your avatar), with the search box on its own line below. Tap the tab you came from to close Search, or any other tab to go straight there. The underline glides over and the tab slides in. It works from an Artist page or a playlist too
- **Original audio, not dubs:** tapes and songs now always play a video's original audio track, never a dubbed one, and only use an audio description track when it's the only one. A link refresh or fallback mid-song stays on the same language, and saving offline and Gemini lyrics use the original audio too. Songs with one audio track, which is almost all music, play exactly as before
- **Search your playlists:** the Add playlist tile is gone from Library. Two pills sit above the grid: "+ Add playlists" and "Search Playlists", which stretches into a name box and filters your playlists as you type (capitals, accents and spaces don't matter)
- **Magnifier search button:** the search button is a round magnifier on every screen size, lined up where "minim" sits on Home, so it never crowds the tabs or wraps on small phones or big fonts
- **Smoother motion:** tabs slide to their new place when you switch between a logo tab and a magnifier tab, and playlists fade out or glide into place as they filter
- **Credits:** the credits in Settings → About now say "Designed by Gaurab" and "Built by Charlie (Sesame AI)". Google Gemini only wrote very early code that Minim no longer uses, so its credit is removed. Gemini lyrics, translation, the chat and the Search shelf are unchanged

5.8.5 was a test build; everything in it is in 5.8.6. Tapes or songs you already saved offline with dubbed audio stay that way until you remove them and save them again.

Download Minim-v5.8.6.apk from the release (Android 9 or newer). It installs over 5.8.5 and 5.8.4 and keeps your library, settings and account.

## 5.8.4 (2026-11-10)

- **Settings, regrouped:** the page is now eight short groups: You, Look, Sound, Lyrics, Gestures, Gemini, Storage and About. Each has a bold title with space around it, and each setting has one short label, with a one-line note only where it helps
- **Sliding option pills:** every choice is one soft pill across the full width. Tap an option and the solid pill behind it slides over in its colours from the playing song's cover, with a light tick if Haptic feedback is on
- **Things moved:** your name is under You, next to your account. Haptic feedback is under Gestures. Lyrics style and timing are Style and Timing under Lyrics. Offline songs and the image cache sit under Storage, each with its own button
- **Privacy text folds away:** "What Minim can see" and "What gets sent" are short lines that open when you tap them
- **Gemini model:** the whole Model row opens the picker
- **About:** "Minim 5.8.4" sits next to Check for updates, with the build and sources on a small line under it
- **Sleep timer tip:** the Home tip now says "Set a sleep timer on Now Playing.", where the timer actually is, and no longer opens Settings

Every setting is still there and keeps its saved value.

Download Minim-v5.8.4.apk from the release (Android 9 or newer). It installs over 5.8.3 and keeps your library, settings and account.

## 5.8.3 (2026-11-09)

- **Gemini lyrics:** a song with no lyrics now shows "No lyrics for this one" with a **Get lyrics with Gemini** button. Tap it and Gemini listens to the song and writes synced lyrics, using your own AI Studio key and the model you picked in Settings. Five small bars move in the cover's colours while it says "Listening…", with Cancel. Nothing is sent until you tap, and without a key the button takes you straight to the key in Settings → Gemini
- **AI lyrics are saved:** each song's AI lyrics are kept on your phone, so they come back straight away next time, even without a key. Real lyrics always win if the song gets some later. One line above the seek bar says "Generated by AI · might not be accurate", a refresh button at the top left tries again (your old lyrics stay if it fails), and Now Playing shows "AI lyrics · tap to open" instead of the lines
- **Full screen lyrics for every song:** tap the lyrics area on Now Playing even when a song has no lyrics. The blurred cover stays behind full screen lyrics
- **Recap story:** new slides, skipped when there's nothing to show: the intro, time listened counting up, compared with the day before ("40m more than Saturday"), your day in hours, your longest session, first and last song, first listens, guess your top song, the top 5 countdown, your #1 with today's and all-time plays, top artist, hearted today, tapes, your day streak, the roast and your personality
- **Top song plays behind the recap:** it fades in on its own player, so your queue and stats aren't touched, and a sound button mutes it. Close the story and your music picks back up. Tap the #1 cover to play it for real, or the artist to open their page
- **New recap card:** a 9:16 story-size card with the top song's cover big at the top, your personality as a pill, time listened in large type and your top artist. Save the day's top songs as a playlist from it
- **No blur in the recap:** every slide and the card use solid colours from the cover, checked for readable text in Light and Dark mode
- **Repeat one counts every loop:** each loop counts as a play once 30 seconds of it has played, with its own listening time. A one-song queue on repeat all counts every loop too
- **Stats for tapes:** tapes now count in Stats and the recap, next to songs, with your top channel and time saved by playing faster

5.8.0 to 5.8.2 were test builds. The moving colour field tried behind full screen lyrics in 5.8.0 was dropped.

When you tap Get lyrics with Gemini, the song's audio, title and artist are sent to Google Gemini with your own key. Nothing is sent otherwise.

Download Minim-v5.8.3.apk from the release (Android 9 or newer). It installs over 5.7.0 and keeps your library, settings and account.

## 5.7.0 (2026-11-07)

- **tapes:** a new tab for YouTube channels, as audio. Tap the + tile to add a channel by name or link, and its uploads play like songs without the video. Shorts and anything 60 seconds or shorter stay out
- **Tape shelves:** Continue listening with a progress line and minutes left, New this week, then a row per channel. Tapes pick up where you stopped, finished ones go dim with a tick, and a dot on a channel's photo means a new upload you haven't started
- **Chips on tapes:** Under 20 mins and 30+ mins filter every shelf, and New to You finds uploads from channels you don't follow yet
- **Channel pages:** tap a channel's photo, its name on Now Playing or Go to channel in a tape's menu for its subscriber count, a Follow / Following pill, and Latest and Popular
- **Captions:** while a tape plays, tap CC next to the three dots on Now Playing to read its YouTube captions in Full Screen Lyrics. A pill switches languages when there's more than one
- **Speed and sleep timer:** in Now Playing's three dots. Tapes play at 1x, 1.25x, 1.5x or 2x and each channel keeps its own speed. The sleep timer has 15 to 60 minutes, Custom and End of this song (or tape), with a countdown in the top left. It's no longer in Settings
- **Liked:** Liked Songs is now just Liked, with Songs, Tapes and Artists chips. Offline has Songs and Tapes chips. The heart likes tapes, and tapes can be saved offline from the button next to CC
- **Like artists:** a heart next to Shuffle on Artist pages. Liked artists show up under Liked → Artists
- **Mini player progress:** the pill fills slowly from the left as the song plays, and slides back when it changes. The floating pill is narrower too
- **Edge fades:** lists fade out under the header and behind the floating mini player instead of being cut off
- **Discover moves to Search:** with the search box empty, Search shows your Discover shelves, your top artists and a daily shelf Gemini picks and names itself. Swiping up on Home no longer opens Discover
- **Full Screen Lyrics** has the same seek bar as Now Playing
- **Crash screen:** if Minim crashes, the next time you open it you'll see "Minim crashed last time" with Copy, Share and Continue, even for crashes while it starts. Nothing is sent unless you tap Share

Once a day at most, a short summary of what you play (top songs and artists, recent plays and likes) is sent to Google Gemini to pick the Search shelf. Nothing else is sent for it.

Download Minim-v5.7.0.apk from the release (Android 9 or newer). It installs over 5.6.0 and keeps your library, settings and account.

## 5.6.0 (2026-11-05)

- **Lyrics translation:** in Full Screen Lyrics, tap the new translate button in the top right to get the English meaning under every line. It only shows up for songs that aren't in English, like Hindi, Hinglish, Spanish or Korean
- **Smooth reveal:** gaps open under the lines and shimmer while it says "Translating", then the English fades in from top to bottom in smaller, dimmer text. The line that's playing stays in the middle
- **Instant repeats:** each song is translated once and saved on your phone, so playing it again shows the translation straight away, even after a restart. Translation stays on for the next songs until you tap it off
- **Same Gemini setup as the chat:** it uses your own AI Studio key if you've added one in Settings, otherwise the built-in one. If Gemini fails or takes too long, a note says "Couldn't translate, tap to retry"

The lyrics, song title and artist are sent to Google Gemini to translate them. Nothing else is sent.

## 5.5.2 (2026-10-30)

- **Festival themes:** during a festival, Home gets a full-screen wallpaper, colours taken from it, the festival's own greetings and a festive like burst. First up is **Diwali, 1 to 10 November**, with gold and orange sparks when you like a song
- **Bass boost:** a new row in Settings under Volume boost, with Off, Warm, Punchy and Heavy. It brings the kick and bassline forward without muddying voices, and won't crackle even with Volume boost on Loud
- **Diwali greetings:** during Diwali only the Diwali lines rotate, every 7 seconds, and the first one you see matches the time of day. Diwali day (8 November) has its own lines, and the top artist takeover gets Diwali lines too
- **Wallpaper edge to edge:** on Home the wallpaper goes right behind the clock and battery and behind the navigation bar, and those icons turn light or dark to stay readable
- **Other screens keep their colours:** Settings, Now Playing, Search, Artist pages and lists opened from Home show their own colour behind the clock and navigation bar, fading in as they open, so the wallpaper never flashes through
- **Preview a festival early:** in Settings, tap the version number 7 times to turn the next festival on now. Long-press the version during the preview to see the festival day's lines. Tap 7 times again to turn it off

Themes come from the `themes` folder in this repo, so new festivals arrive without an update. If a theme can't be downloaded, Home stays as it is and the usual greetings carry on.

## 5.5.1 (2026-10-28)

- **Mini player to Now Playing:** the pill now turns into Now Playing. Swipe up and it follows your finger, swipe down or press Back and it shrinks back into the pill
- **Up next:** the pill stretches into the Up next screen. Hold ≡ to drag a song to a new place, tap × to remove it. Up next now starts at the song that's playing
- **Heart:** liking a song bounces the heart and bursts small dots in the cover's colour. Double-tap the cover to like it with a big floating heart (when double tap is set to Like in Settings)
- **Settings** grows out of your profile picture and shrinks back into it
- **Seek bar:** it thickens under your finger, shows a time bubble while you drag and dips the sound softly when you let go
- **Search:** the search pill stretches up into the search bar and goes back into the pill on Back

This release includes everything from 5.5.0 (the mini player morph, heart, seek bar and search animations) and 5.5.1 (the Up next morph, drag to reorder, and Settings from your profile picture).

**Good to know:** Up next now starts at the song that's playing, so songs you've already played aren't listed there anymore. Previous still goes back to them.

## 5.4.1 (2026-10-27)

- The **Spotify, YouTube Music and YouTube logos** under imported playlists now come out the same size: the same icon height, and letters as tall as the "from" next to them
- **Save offline** is now in the Now Playing menu (the three dots, top right), right under Add to playlist. It shows a small ring while the song saves, then changes to Remove from offline

## 5.4.0 (2026-10-27)

- **Save offline:** long-press a song, a playlist or Liked Songs and tap Save offline. Songs save in the best quality YouTube offers, with their lyrics and cover, on Wi-Fi or mobile data, and play with no signal. Find them under **Offline** in Library
- Long-pressing a playlist now opens a small menu (Save offline, Delete playlist) instead of going straight to delete
- Settings shows how much space offline songs use, with **Remove all**
- The **Download Now** button in the update pop-up is now a solid pill that stands out on any colour
- Updates keep downloading on mobile data when you leave the app, and pick up where they stopped if the signal drops
- Imported playlists show the full **Spotify, YouTube Music or YouTube logo**, in the app's colours

## 5.3.2 (2026-10-27)

- **+ Add songs** on every playlist: search, tap + to add, and keep going. Songs already in the playlist show a tick, and with an empty search box you get your recent and liked songs
- **Rename playlists:** tap a playlist's name, type the new one and tap Done (Back keeps the old name)
- Imported playlists now show a small **Spotify, YouTube Music or YouTube logo** under the name, in the app's colours
- **Built-in Gemini:** Settings → Gemini now shows your device token with a Copy button. Once it's added in the Firebase console, built-in Gemini works on that phone. Until then the chat says the phone isn't approved yet and offers your own key

## 5.3.1 (2026-10-26)

- Fixes the crash when importing a Spotify playlist or a list of songs (seen on Android 9)
- Whatever goes wrong during an import now ends as a failed import on the Library card, never a crash

What happened: one of the patterns Minim uses to tidy song titles (dropping things like "(Live)" or "[Official Video]" before searching) was written in a way that Android's text engine refuses, even though it worked in testing. Every Spotify and song-list import hit it. YouTube playlist imports didn't use it, so they kept working.

- That pattern is fixed, and every other pattern in the app (lyrics, greetings, update notes, Gemini settings, links) was checked against Android's engine and tidied the same way.
- A new test checks every pattern in the app against Android's engine, so this can't slip through again.
- If an import still fails for any reason, tap the card to see why.

## 5.3.0 (2026-10-26)

- Import playlists from YouTube, YouTube Music, Spotify or a list of songs
- Share a playlist link to Minim to import it
- Review the matches before saving, and pick another version for any song
- Swiping in the Gemini chat no longer opens Discover

New in Library: tap **Add playlist**, then **Import Playlist**.

- Paste a YouTube or YouTube Music playlist, album or mix link, a Spotify playlist or album link (spotify.link short links too), or a plain list of songs, one per line. The line under the box says what Minim found.
- Or share a playlist link from Spotify or YouTube Music and pick Minim. The import box opens with the link filled in.
- Spotify playlists are read without a login or key, up to 1,000 songs. Private playlists need to be made public first.
- The import runs in the background with a live count on Library, so you can keep listening. Tap the card when it's done, or ✕ to cancel it.
- On the review screen, songs Minim isn't sure about are marked. Tap one to pick another version or leave it out, then Save. It becomes a normal playlist with "from Spotify" (or YouTube, or your list) under its name.
- While the Gemini chat is open or closing, a swipe up on Home no longer opens Discover.

## 5.2.1 (2026-10-25)

- Gemini replies no longer freeze faded out or go missing
- The chat's input bar drops back down when the keyboard closes
- Taps on the mini player, tabs and Settings work after closing the chat
- A calmer thinking animation: the sparkle breathes instead of spinning

Fixes for the Gemini chat from 5.2.0:

- Replies always finish fully visible and complete, even when they stream in fast, when you close and reopen the chat, or when Minim goes to the background.
- After you close the keyboard (with Back or by tapping outside it), the input bar goes back to the bottom of the sheet. Tapping anywhere in the chat outside the input bar now puts the keyboard away.
- A closed chat can no longer stay on screen invisibly and swallow your taps, even if you close it the instant it opens.
- New chat in the middle of a reply no longer lets the old reply leak into the new chat.
- If Gemini opens an artist page after you've already closed the chat, it no longer pulls you away from the screen you went to.
- The sheet keeps the right size when the screen turns.

## 5.2.0 (2026-10-25)

- Ask Gemini: a chat that finds, plays and queues songs for you
- Open it from Ask Gemini on Home or Ask on Now Playing
- It can translate lyrics, roast your stats and build playlists
- Pick the model and add your own free key in Settings

The chat can search and play songs, add them to Up next, like the song that's playing (with Undo), open artist pages, explain or translate the lyrics of the current song, look at your recent songs, liked songs and listening stats, and put together a playlist you can rename and trim before saving. Replies are short, in any language. The chat is kept while Minim is open and wiped when you close it.

Settings → Gemini has the model (Gemini 3.5 Flash-Lite by default, Gemini 3.1 Flash-Lite, or Custom for any model ID from Google AI Studio) and a place to add your own free key from https://aistudio.google.com/apikey. The key is encrypted on your phone, left out of Android backups, and never synced or logged.

Privacy: chat messages go to Google Gemini; on the free tier Google may use them to improve its models.

## 5.1.0 (2026-10-25)

- Tap any line in full screen lyrics to jump the song there
- Home greetings change every 7 seconds, with 88 new lines
- New greetings about your listening, like your most played song
- New greetings arrive from GitHub without an update

In full screen lyrics, a tap jumps to that line (your Lyrics timing setting is taken into account) and a double tap still plays or pauses.

Apart from the time-of-day greetings, every Home greeting now comes from greetings/greetings.json in this repo. Minim checks it every 10 minutes while it's open, and new lines join without a restart. Listening greetings only show when there's something to say, so play a song a few times to see them.

## 5.0.0 (2026-10-25)

- Sign in with Google (optional) from Settings to back up your music
- Likes, playlists, stats and history sync across your phones
- Changes made offline sync when you're back online
- Includes the 4.9.10 crash fix and crash report card

Signing in is optional and Minim works the same without it. Your first sign-in merges this phone's music with your account, so nothing is lost. If you sign in with a different Google account, Minim asks whether to Merge, Start fresh or Cancel.

Minim only gets your name, profile picture and email. It never sees your password and can't access your Gmail, Drive, contacts or anything else in your Google account.

## 4.9.10 (2026-10-25)

- Fixes a crash in 4.9.9 when a song has no lyrics ("Lyrics not available"), which could close Minim on opening or after playing a song
- If Minim ever crashes again, the next time you open it a small card shows the crash report with a Copy button

## 4.9.9 (2026-10-24)

- Flow on the Now Playing lyric line, with narrower lines that slide
- Colours fade smoothly from one song to the next
- Smooth tab switches with a gliding underline
- Lists slide in, Up next glides and covers fade in
- Pills respond when you press them, and Stats numbers count up

## 4.9.8 (2026-10-24)

- Sharper HD artwork everywhere
- Update pop-up now shows up on its own when a new version is out
- Up Next pill on Now Playing replaces swipe up and hold
- Tap the lyric line for full screen lyrics over a blurred cover
- Flow: word by word lyrics, with a Lyrics style setting (Flow or Line)
- "Lyrics not available" when a song has no lyrics

## 4.9.7 (2026-10-24)

- Home player buttons now sit in three circles below the song
- Up next uses the same clean rows as search and playlists
- New menu on Now Playing: add to playlist, artist, share, sleep timer
- Settings pills no longer get cut off at the top
- Music pauses before an update installs

## 4.9.6 (2026-10-23)

- Artist photos are perfectly round everywhere now, no more cut edges
- Songs in search and playlists sit in clean new filled rows
- Festival greetings for Bihu, Diwali, Eid and more, fresh from GitHub
- Minim now tells you when an update is out and installs it for you
