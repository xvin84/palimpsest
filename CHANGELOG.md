# Changelog

**English** | [Русский](CHANGELOG.ru.md)

## 0.9.4 — 2026-12-05

- **Find clips from the player.** Palimpsest searches YouTube with the artist and track title. YouTube links open separately; a local video or a direct video link can play in sync with the track.
- **Android TV looks more like Palimpsest on mobile.** Choose Notebook, Cover or Console with the remote. The styles share mobile colours and typography, while the TV layout keeps large controls and a visible focus.

## 0.9.3 — 2026-12-05

- **Android TV and large screens.** The same APK opens a remote-friendly layout on Android TV, Google TV and large tablets. Choose Automatic, Mobile or Android TV in Settings to override it.
- **Watch a video with a track.** On Android and desktop, attach a local video or a direct video link and optionally save an offline copy. The video follows the music when you pause or seek. YouTube links open separately.
- **Protect fragmented M4A files.** Palimpsest skips unsafe tag writes that could leave some downloads unreadable. This prevents new damage but does not restore already damaged files.

## 0.9.2 — 2026-12-01

- **Share audio files.** Send a track through the Android share sheet, or copy one or more files to the clipboard or save them to a folder on desktop. Cloud audio is taken from the cache or fetched temporarily, without adding it to library downloads.
- **Playback fixes.** Archived versions use their own duration and ReplayGain tags. Invalid ReplayGain no longer mutes playback, and desktop reports decoding failures instead of treating them as the end of the track.

## 0.9.1 — 2026-11-17

### Video from a track, redesigned
- **Three looks after the app's styles.** *Notebook*: a ruled page with a margin, the cover pasted in as a photo,
  the spectrum in pen strokes. *Cover*: the whole frame in the cover's colour, the cover breathing with the bass, big
  headlines. *Console*: meters, an LED spectrum, the file's format and the track's waveform with a playhead; lyrics
  come with their timestamps.
- **A live still of the video** in the window, redrawn as you pick the look, lyrics or cover, vertical or horizontal.
  The phone and the computer draw the very same frames.

### Albums
- **One album page instead of two.** The service's whole tracklist with your songs in their places («you have 1 of
  21»), playable and downloadable from there. An album from your files with no service link is found by name — on
  Yandex, or on YouTube Music when Yandex isn't connected.
- The buttons under an album's or a list's header fit on any phone (they used to squeeze off the edge).

### Also
- **Cover** takes the colour the cover reads as overall: a black-and-white cover gives graphite, not the colour of
  a little skin in it; a green field stays green.
- The artist and the album under the song's title open their pages again in every player style — also for songs
  from the wave.
- The library follows the song that starts, so what plays is always one glance away.
- **Nostalgia wears its era**: while it plays, the app takes the colour of those years — cassettes, compact discs,
  Winamp green, the glossy iPod's blue, Holo, flat-design pink — and the station says which era it is.

## 0.9.0 — 2026-11-12

### New look
Three styles from the 0.9 sketches, on the phone and the computer alike (Settings → Style):
- **Notebook** — the Palimpsest look grown up: warm ink and paper, bookish Literata titles, calmer.
- **Cover** — every screen takes the playing cover's colour and changes with the song; big Unbounded headlines,
  glass panels, a big white play button. It replaces Glass.
- **Console** — an instrument panel for those who care what plays: format, bit depth, bitrate and ReplayGain chips,
  the track's waveform, a live spectrum, why this song came up and what's next; monospaced figures and one lime light.

Lane stays. Vinyl and Mono are gone: if you had one of them, you now have Notebook or Console.

## 0.8.3 — 2026-11-12

### Fixed
- **Songs cut off and the next one started** (most often on the computer, with songs just downloaded): lyrics found
  for a playing song were written into its file while it played. They now go in once the song has finished.

### New on the computer
- **«Not this»** beside the wave in the player bar: the song (or, from the note, its artist) is out of every wave for
  good; the wave's settings list them to bring back.
- **The queue in parts**, as on the phone: played (folded), now, next — drag rows by the handle — with a line on what
  comes after the end, and a menu to stop after this song, save the queue as a playlist or clear what's next.

## 0.8.2 — 2026-11-12

### New
- **SoundCloud**: search, artists and playlists, songs play and download as tagged `.m4a` with the cover — phone and
  computer; SoundCloud links open right in the app. From some countries it needs the proxy, like YouTube.
- **AutoEQ by headphone model**: in the equalizer type your model, pick it from ~9 000 measured ones, and the
  correction is on (no more copying a file from GitHub). Phone and computer.
- The library says when **songs are in it twice**, with a way to merge them.
- An artist's page shows **your albums** of theirs.

### Fixed
- Internet radio opens on **your country's stations** (the system's region), not France's.

## 0.8.1 — 2026-11-12

### Fixed
- **The app crashed after a like** on big libraries — and so the like never reached the computer. Background work that
  fails now goes to the error log instead of closing the app.

### Changed
- **Phone ↔ computer sync knows a playlist by a shared id**: renaming it on either side keeps it the same playlist,
  and its name and picture travel too (they didn't). When both sides changed it while apart, the later name and
  picture win, and the songs keep what each side added and removed, in the order of the side changed later.
- **The library breathes again**: My Wave, the offline wave, Nostalgia and internet radio are one row of small tiles
  instead of four big cards, so the songs start on the first screen. The wave's tuning, the offline wave's moods (⋮)
  and Nostalgia's year (✎) sit in the tiles' corners.

## 0.8.0 — 2026-11-12

### New
- **The wave from your own files learns as it plays.** A song skipped in its first half minute makes its artist rarer
  for the rest of the session and itself rarer for weeks; **«Not this»** (👎 in the player while a wave plays) leaves a
  song — or its whole artist — out of every wave, and My Wave's settings list them to bring back; the same artist
  doesn't come back within a few songs; a **«familiar ↔ new»** slider; **«why this one»** under the song (a favourite,
  an artist you play a lot, not heard in a while…). The offline wave is now a real station: saved with the queue,
  «shake up», and it never runs dry in a small library. On the computer it's «My files» among the wave's sources.
- **«Nostalgia»**: pick a year, and it plays that year and three either side — the hits of those years from Yandex Music
  and YouTube, mixed with your own songs tagged with them. In the library on the phone, in My Wave on the computer.
- **The queue grew up.** Sections — what played (folded away), now, next — and what comes after the end. ⋯ — stop after
  this song, save the queue as a playlist, clear what's next. Whole artists (your songs of theirs, or their popular
  ones), albums and playlists go into the queue, next or at the end.
- **When the queue runs out, music goes on** with songs like the last one — Yandex's radio by it, or the wave from your
  files — added after what played (Settings → Playback; on by default).
- **Shuffle sounds shuffled**: no artist twice in a row, each artist's songs spread across the list.
- **Search in either alphabet**: «vektor» finds «Вектор А», «эминем» finds «Eminem».

### Fixed
- **Android 15–16 (realme and others): «Unexpected runtime error» at a song change**, the music stopping — and, played
  again, carrying on from where it broke off rather than from the start. Android's new loudness control lost track of
  the decoder; Palimpsest no longer uses it (ReplayGain evens loudness out here anyway).
- Play after the queue has played out does something again — the last song starts over.
- An artist's play button says «Listen» (it said «Downloaded»).

## 0.7.0 — 2026-11-12

### New
- **Playlists, properly.** A cover of their own — your picture, or four album covers from it; **Listen through** —
  a few seconds of each song from about a third in, one after another, to hear what a playlist is; **share the whole
  playlist** as a picture, as a list with links, or as an `.m3u8` file other players open; songs **drag into order**
  by the handle and swipe away (with Undo); several songs added at once; Duplicate; Save as `.m3u8`. Deleting asks
  first and can be undone. Phone and computer.
- **Music links from anywhere.** Spotify, Apple Music, Deezer, SoundCloud and Tidal links open the same song on Yandex
  Music or YouTube (found through song.link); a link pasted into search opens it. Phone: Services has a button to let
  Android open music links here — since Android 12 it sends them to the browser until allowed. Computer: Ctrl+V a link
  anywhere outside a field.
- **The queue reorders** on the phone: drag a song by its handle.
- **«Add to library» / «Remove from library»** for songs from services.
- Downloads can **wait for Wi-Fi**; music and download folders are **picked in the system's folder picker**.

### Fixed
- **The offline wave said «no downloaded tracks»** on any library whose audio wasn't analysed yet — it played nothing.
- **A song playing in silence** (the bar moving, no sound, and it seeming to start half a minute in): a watchdog now
  notices it, brings the sound back from where it went quiet and writes what it saw into the error log (Settings →
  About → Errors) — send it over if it happens.
- **Bandcamp didn't play** (Bandcamp changed its pages); a song that won't load says so instead of the queue silently
  running out, and a Bandcamp track sold only to buyers says that.
- **Songs only played from search or a wave piled up in the library** with no way to remove them.
- **Sync between the phone and the computer** kept up only every three hours: a like or a playlist edit now reaches the
  other side within seconds, opening the app catches up, the computer pulls Yandex likes by itself, and the sync says
  how many songs one side has no file or link for.
- **Changing the language stopped the music**; it now plays on from the same second, and Settings open again.
- YouTube or Bandcamp that don't answer **offer a proxy right in search** and give up after half a minute instead of
  spinning for good; saving the proxy is confirmed.
- Notes and errors **showed under the full-screen player**, unseen («no lyrics found», a song that wouldn't load).
- Swiping one song out of a list no longer takes the next ones with it.
- **EQ bands jumped to the finger** when the page was scrolled over them; now only the knob moves them (double-tap: 0).
- Ending an A/B comparison goes back to the current file; internet radio says «Internet radio», not «External file»,
  and Next is greyed out on a station; the lyrics mode buttons stay longer; computer playlists are numbered by place.

## 0.6.2 — 2026-10-29

### Fixed
- **Handing music from the phone to the computer skipped through the whole queue** for some songs — the cover sent
  along was taken for the song itself (it happened to the first dozen songs with a picture). Now they play; and if
  three songs in a row won't, the computer stops and says why instead of running through everything.
- **«Take from the phone»** on the computer did nothing.
- **A flutter in the sound** after handing music over, on both sides: the fades now glide smoothly.
- Two fingers on the phone **only move the music**: nothing under them gets pressed, scrolled or dragged, and no
  note pops up after. When the computer can't be reached — or there's nothing to move — the computer at the top
  shakes its head instead of an error sheet.
- NetEase lyrics no longer start with the credits as raw text (`{"c":[{"tx":"作词: "}…]}`); lyrics saved that way
  clean themselves when read.
- Internet radio: the words of the song on air show as soon as the first source has them.
- The phone's full-screen players show the generated cover for songs without a picture.

## 0.6.1 — 2026-10-29

### New
- Phone: **two fingers up** anywhere in the app send the music to the computer, **two fingers down** take it from
  there; an arrow shows where it's going while the fingers move.
- The phone and the computer **check they can reach each other** (the phone every 20 s and whenever the app comes to
  the front, the computer asks a quiet phone directly): the handover button is grey while the other side isn't there,
  and a tap on it says what to do and looks again.

## 0.6.0 — 2026-10-29

### New
- **Music moves between the phone and the computer.** «Send to the computer / phone» and «Take from…» in the player
  carry the queue, the second it's at and the wave on. The cover flies off — sparks behind it, a dotted beam to the
  other device — and lands there with a ripple; the music fades out on one side and in on the other. Songs one side
  doesn't have play from the other over Wi-Fi, the same file, seeking included.
- **Internet radio** on both: ~50 000 stations from the Radio Browser catalog (search, genres, the country's most
  listened), starred and recent ones, any stream or `.m3u`/`.pls` by its link. What's on air shows as the song, in the
  notification too, and «Lyrics» shows that song's lyrics. Plain-http stations play, HLS ones too.
- **My Wave from more places**: YouTube Music's endless mix started from your favourite songs, Bandcamp by genre, or a
  mixed wave of your own files, Yandex, YouTube and Bandcamp in the shares you set (My Wave → tune → Source).
- **«Shake up the wave»** — the round arrow in the player while a wave plays (and on the My Wave card): a fresh session
  that avoids everything already heard, starting now.

### Fixed
- The wave **went round in circles** after a restart: the last batch came back as an ordinary queue and looped. Now the
  station is saved with the queue and carries on, never repeating a song (it remembers the last 400).
- The wave **stopped** when Yandex quietly dropped its session or a batch failed — now it opens a new one and retries.
- Computer: the wave didn't tell Yandex what was heard and skipped, so it never adapted; now it does.
- Computer: a track whose download broke off (or was still downloading for «next») could play cut short or fail —
  every time, even after a restart. Half-downloaded files are never played now.

## 0.5.1 — 2026-10-28

### Fixed
- Phone: **the app crashed as soon as it got to a song's lyrics** (0.5.0). The new check for stand-in lyrics was
  written in a way Java on the computer accepts and Android doesn't.

## 0.5.0 — 2026-10-28

### New
- Computer: **a new look.** Still Palimpsest — warm paper, the accent from the cover, a serif in the titles — but
  finished:
  - all the text is set in Manrope (everything but the titles used to be the system's font), sizes and corners on one
    scale;
  - only what's playing, the play button and a screen's main action stay orange;
  - buttons, fields, switches and sliders of its own, compact, instead of Material's finger-sized ones;
  - **a track table with real columns**: click a header to sort, the date added, a heart to click right in the row,
    bars that move with the music by the playing track;
  - the sidebar grouped with Settings at the bottom; a lower player bar with the heart by the title;
  - lyrics larger and in more contrast: the sung line bright, the far ones slightly out of focus;
  - the track menu, every window (tags, moving, deleting, versions, video, My Wave), Settings, keyboard shortcuts,
    History, Upgrade to FLAC, Search, artist pages and Services in the same style, without gradients; Lane too.
- Phone: **the same look, made for the phone.** All the text in Manrope (it was the system's Roboto); quiet outlined
  chips instead of orange pills; only what's playing stays orange: bars over the playing track's cover, while likes,
  ranks, History's figures, search kinds and Settings' tiles turned neutral; the heart jumps with a ring when liked;
  the offline wave has a wave sign and a play button instead of «▶»; empty screens get the same drawings as on the
  computer. Lane, Glass, Vinyl and Mono keep their character, in Manrope too.
- Computer: **motion.** The cover flies from the player bar into the big player and back, and between its layouts when
  the lyrics are switched on and off; the heart jumps when liked; table rows slide to their places on sort and filter;
  tabs change softly; album tiles lift under the pointer.
- Computer: **a mark and drawings of its own** — a P over a fainter P, a My Wave sign, small drawings on empty screens.
- Computer: **the folder for videos can be chosen** (Settings → Downloads, and in the «Video from the track» window,
  which now shows where it will be saved), and a finished video comes with a «Show» button.

### Fixed
- **Yandex's «subscribe to Plus» line and NetEase's credit lines (作词/作曲) are no longer shown as the song's words**
  — on the phone and the computer, also for ones saved before; the lyrics then come from the other sources.
- Computer: **Space pauses** even after a button was clicked — it used to press that button again (like, lyrics). And
  **typing in Search no longer sets off keyboard shortcuts**.
- Computer: «Show in folder» on Linux opens the file manager with the file selected — the folder used to open in
  whatever the system took for the folder app, or not at all.
- Computer: the lyrics can no longer crash the app when they first jump to the sung line.

## 0.4.10 — 2026-10-27

### New
- **The sung line: by line or word by word** (Settings → Lyrics on the phone, Settings → Library on the computer).
  By line is the default now: the whole line lights up at once; word by word is the karaoke of 0.4.9.
- Computer: **when something breaks, it says so.** Errors go to `crash.log` (Settings → About → Error log), and an
  error the app can't go on after shows a window with what happened and where the log is, instead of the app just
  vanishing. A crash of Java itself (a graphics driver, say) is picked up into the same log on the next start.
- Computer: **drawing without the video card** — turns itself on when the last start died before its window was up,
  and can be switched in Settings → About.

### Fixed
- Computer: **a launch could vanish without a trace** — the process appeared and was gone. Two ways that could happen
  are closed: an error inside the window used to hide it to the tray and leave a process with no working window, and
  every later launch handed over to that process and quit. Now such an error ends the app with a message, and a
  launch waits for the running one to actually show its window — if it doesn't, it's ended and the new one starts.

## 0.4.9 — 2026-10-26

### New
- Computer: **video from a track** (track menu → «Video from the track…») — the same videos as on the phone: the
  cover or the synced lyrics, 9:16 or 16:9, up to 1440p at 60 fps, bars, mirror or a ring; the sound goes through your
  equalizer. Saved to Videos/Palimpsest (Movies on a Mac); the progress, and a way to stop it, are in the sidebar.
- Computer: **My Wave one click away** — in the sidebar, with a knob next to it to tune it: character, mood,
  language and Yandex's activity stations, as on the phone.
- **Covers for music that has none**, on the phone and the computer: made from the name — colours that go together,
  soft light, rings or waves, and the title and artist on big ones — instead of a letter on a flat tile.
- Computer: **lyrics reworked** — the sung line lights up as it's sung (word by word where the lyrics know the words),
  the others fade with distance, the list glides and fades at the edges; scroll it yourself and it stays put until
  «Back to the line»; pauses in the singing show as breathing dots.
- Computer: **smoother motion** — screens, the big player and the side panel slide in, the cover and the name change
  smoothly, play/pause morphs, the track menu opens out of the pointer.
- The blurred cover behind the player is a little sharper everywhere (and in videos).

### Fixed
- **The phone didn't see new versions** until many taps on «Check»: GitHub's API allows 60 checks an hour per address
  and a mobile network shares one address among many people — when it said «limit reached», the app said «up to
  date». Now it asks the release page instead, and says so when GitHub can't be reached at all.
- A new release appears everywhere at once — the phone, pacman and the download links — only after the computer
  packages are built, so `pacman -Syu` never meets a release without them.
- Computer: **keyboard shortcuts didn't work at all**, and the «press the keys» field closed right away.
- Computer: the player bar and the big player had no cover for a track whose cover was found after it was queued.

## 0.4.8 — 2026-10-26

### New
- Computer: **a real track menu** — at the mouse pointer, from right-click or the ⋯ on every row, on the player bar
  and in the big player. Besides the queue, likes and playlists: **edit tags** (title, artist, album, year, number,
  genre, lyrics, cover from a file or found on Yandex, Deezer and iTunes), **move to a folder**, **find it in FLAC**,
  **versions** (the earlier files «Upgrade to FLAC» kept: listen, restore, throw out), **similar tracks**, copy the
  link, show in folder, the Yandex album. The file, its format, bitrate and size are shown on top.
- Computer: **select several tracks** — click, Ctrl+click, Shift+click, Ctrl+A. A bar with Play, Next, Queue and
  More… appears; the menu and the tag editor work on all of them (shared tags only, the rest stay as they are).
- Computer: **keyboard shortcuts like Yandex Music** — K pause, J/L seek, N/P tracks, F/D like and dislike, R repeat,
  S shuffle, M mute, W big player, arrows for volume and seeking, F11 full screen, and more. Every action is in
  Settings → Keyboard shortcuts: see the keys, press new ones, take any off, put the defaults back. Some actions
  (current track's menu, tags, radio, My Wave…) start without a key for you to give one. A Russian layout works too.
- Computer: **pick where lyrics come from** — «Source» above the lyrics shows every variant (saved, in the file,
  LRCLIB, NetEase, Genius, Yandex), timed or not, with its first line; the picked one stays. Settings → Library →
  Lyrics source sets which one is tried first (Yandex gives no lyrics without Plus).

### Fixed
- Computer: tracks that came from the phone sync and then played in My Wave had **no cover and no album** — they are
  filled in from Yandex now (952 of them in one library), and a track that arrives with more later takes it.
- Computer: deleting a file asks first, and **works on Linux** (into the system trash; before, it always failed there).

## 0.4.7 — 2026-10-26

### Fixed
- Computer: the **spectrum under the cover in the big player** no longer flattens into a dashed line in large
  windows with lyrics — the cover gets a little smaller so the title and the spectrum always fit under it. In a
  narrow window with lyrics the spectrum now shows next to the title too.

## 0.4.6 — 2026-10-24

### New
- Computer: **«Upgrade to FLAC»** (Settings → Library) — pick folders, and the app finds the same songs in FLAC on
  Yandex Music for the MP3 and other lossy files there and downloads them with the file's tags and cover. Listen to
  each FLAC against the old file from the same second and accept it («It's the one») or not; the old file goes to
  `.palimpsest/replaced` next to it.
- Library health: **«Fill in tags»** for untagged tracks — the artist, title, album, year, genre, number, cover and
  Yandex link come from Yandex Music, Deezer and iTunes (even by the file name); what the file already says stays.

### Fixed
- **Covers for old downloads**: Deezer and iTunes are searched too, not only Yandex and MusicBrainz (which doesn't
  answer from Russia without a proxy). Junk tags fall back to the file name, the length no longer has to match for a
  cover, a cover.jpg next to the file goes inside it, and WebM and other files that can't hold a picture keep the
  cover as a link.
- **Shrinking the library, the audio analysis and downloads go on in the background**, with the app closed and the
  screen off. The first time, the phone asks whether the app may run in the background — say yes.
- **FLAC versions**: the found counter no longer drops to zero; «found» means Yandex really gives it in FLAC (other
  releases of the song are tried too), the rest are told apart as «only MP3/AAC» and «not found». Without Yandex Plus
  the search says so up front — before, it found songs and then quietly downloaded nothing.
- «Refresh library» and «Re-read all tags» no longer stop when you leave Settings, show their progress and say what
  changed (on the phone and the computer).
- Tapping «Library» from deep in Settings opens the library at once — no closing the pages one by one.

## 0.4.5 — 2026-10-22

### New
- Computer: **an icon in the tray** (the notification area or the menu bar) on Windows, macOS and Linux. Click it to
  show or hide the window, middle-click to pause, scroll over it for volume; right-click for the menu: the track,
  pause, next, previous, like, quit.
- **Closing the window keeps the music playing** in the tray. To quit, use «Quit» in the icon's menu or Ctrl+Q.
- **Four looks for the icon** (Settings → Window and tray): a letter with a dot that breathes, bars that dance to
  the music, a spinning record, or a plain one. It moves only while music plays.
- Launching Palimpsest again brings up the one that's already running instead of starting a second.

## 0.4.4 — 2026-10-22

### New
- **Arch Linux**: Palimpsest installs and updates with yay or pacman like any other program — add the repository
  from the README once, then `yay -S palimpsest-bin`. It uses the system's ffmpeg.
- Computer: **settings laid out like on the phone** — sections with a short note on what's inside, a search over every
  option, and pictures of the styles.
- Computer: **choose the language** — as in the system, Russian or English; it changes at once, no restart.

### Fixed
- Computer, .deb and .rpm: music didn't play, because the ffmpeg that comes with the app wasn't allowed to start.
- Computer: the mouse wheel and touchpad change the volume when over it.
- Computer: the queue shows on the full-window player too (it opened behind it).

## 0.4.3 — 2026-10-21

### New
- **Library health** (Settings → Library, Storage): tracks without a cover, lyrics or tags, duplicates, lossy and
  hi-res files, new versions and audio not analysed — each with its list and a one-tap fix.
- **Audio analysis**: tempo, key (Camelot) and energy of every track, worked out on the phone; shown on the track page.
- **Offline wave moods**: calm, energetic, focus, sad; the mix is ordered so tempo, key and energy flow.
- **Storage budget** (Shrink the library): the library is kept within a size — favourites and often played tracks stay
  as they are, the least played become AAC 256; now, or by itself once a week while charging.
- **Links**: Yandex Music, YouTube and Bandcamp links open in the app — tapped or shared.
- **Karaoke**: lyrics with word timings (enhanced LRC, NetEase) fill the sung line word by word.
- **Sync with the computer** over the home network: likes, own playlists and history; pairs with a 6-digit code,
  syncs on demand, on launch and in the background.
- **MP3 → AAC 192** in Shrink the library: for MP3 and other lossy files of 256–320 kbps, about 40 % smaller
  (a second lossy pass — said plainly).
- Desktop: **media keys and the system's player controls** on Linux (MPRIS); «Sync with the phone» setting.

### Fixed
- Update notes are shown in the app's language, and no longer break mid-sentence.

## 0.4.2 — 2026-10-21

### New
- **FLAC versions** (Settings → Library/Downloads): for every file stored as MP3/AAC the app looks for the same
  recording on Yandex Music — by the file’s link, or by artist, title and length — and downloads the FLAC as a version
  next to it. In the player you compare them A/B at the same second and answer «Same song?»: only «yes» replaces the
  file (the old one goes to history), «not it» drops the find for good.
- **Shrink the library** (Storage): hi-res FLAC → CD-quality FLAC (16-bit; sounds the same, ~40 % smaller), or AAC
  256/128 kbps. Converted on the phone with tags, cover, lyrics, link and ReplayGain; originals deleted or kept as
  versions. A trial run on 3 tracks first. A result of the wrong length is refused.

### Fixed
- «Replace with FLAC» saved some tracks as .m4a: Yandex sends FLAC inside MP4 — it’s now unpacked into a real .flac,
  bit for bit.
- Covers were never written into FLAC files (cover search and downloads).
- MP3/M4A service links went into a tag field nothing read back — YouTube downloads lost their link after «re-read tags».
- With a lyrics translation the sung line drifted to the bottom; it now rests a little below the top (desktop too).

## 0.4.1 — 2026-10-21

### New
- **Three more styles**: Glass (the cover blurred over the whole screen, controls on frosted glass), Vinyl (the cover
  becomes the label of a spinning record, with a tonearm and warm retro colours) and Mono (black and white only,
  a monospace font, an ASCII progress bar). Picked next to Palimpsest and Lane.
- **A choice of app icons**: Classic, Vinyl, Layers, Neon, Cassette, Lane — Settings → Appearance.
- **Palimpsest for the desktop**, a full app: the library as a track table plus albums, artists and folders, favourites
  and playlists, a queue, Yandex Music (sign-in by code, My Wave, likes, playlists), YouTube Music and Bandcamp, search by
  kind, artist and album pages, downloads with tags, synced lyrics with translation, a full-window player, history, the
  Palimpsest and Lane styles, keyboard shortcuts. Packages for Windows, macOS and Linux are in this release.

### Fixed
- **«Blocked for security reasons» on some phones**: releases were signed with a development certificate that Play
  Protect blocks. They now use a proper key; installed copies update in place as usual.
- In the Lane style the lyrics could run over the track title.

## 0.4.0 — 2026-10-20

### New
- **Styles**: a «Style» section in Settings — Palimpsest (as before) and the new **Lane**. In Lane the cover fills the
  top of the player and melts into a backdrop of its colour, the whole app is tinted by it, headings are set in Manrope,
  buttons are white pills, the seek bar is a hairline and the mini player floats as a card. One tap switches; works with
  the dark, AMOLED and light themes.
- **Reworked settings**: categories with summaries, a search over every option, an explanation under each one.
- **Search by kind**: all / tracks / artists / albums / playlists, a best-match card on top (search for an artist and
  get their card and their songs first), sort and filters, «Show more», recent searches. YouTube Music artists, albums
  and playlists open in the app.
- **Bandcamp** as a source: search, artist and album pages, streaming and downloads (MP3 128). Paid-only tracks are
  skipped with an explanation. From Russia it needs the proxy setting.
- **Delete and move files** from a track's menu. Deleted files go to a trash (Storage → Trash): undo right away or
  restore later with likes, history and playlists. Retention time and size limit are adjustable, or the trash can be off.
- **Lyrics saved into files**: lyrics found or picked go into the file's tag (timed when there are timings), so any
  player shows them. Downloads carry the lyrics chosen in the app. Can be switched off.

### Changed
- Lyrics videos look for synced lyrics in every source (the file, Yandex, LRCLIB, NetEase); only when there are none
  anywhere is the cover used. Plain lyrics don't count for videos.
- The library remembers its sort and filters.
- In History and Most played a tap plays the track, a long press opens its menu (it used to open the tag editor).
- With no network the queue leaves out cloud tracks that aren't cached, and when the network drops the player jumps
  to what it can play.
- Library search ignores case in any alphabet.

### Fixed
- The My Wave card sometimes appeared only after touching the screen.
- Covers and streams from CDNs with broken IPv6 could take 15 seconds and still fail.

## 0.3.3 — 2026-10-19

### Fixed
- The backdrop of rendered videos is a smooth blur of the cover, not a blocky grid of enlarged pixels.

## 0.3.2 — 2026-10-16

### New
- **Choose the lyrics source**: the «Source: …» chip above the lyrics lists every variant found — the tag, a `.lrc`,
  Yandex, LRCLIB, NetEase and Genius — marked synced or plain, with the first lines. A hand-picked text stays put.
- **Video quality**: Standard · 1080p · 30 fps, High · 1080p · 60 fps, Max · 1440p · 60 fps. Mode, format and quality
  are remembered, so the next render starts from them.

### Changed
- Synced lyrics always win: if the tag holds plain text and a timed version exists elsewhere, the timed one is used.
  With no lyrics or only plain text, the app looks for synced lyrics by itself when the track opens.
- Screens just slide up and down again — no blur, no "sucking in". Predictive back is off.
- Video lyrics are bolder with a soft shadow, like subtitles; the sung line takes the track's colour.

### Fixed
- Renders could stop with "Muxer error: no output sample written in the last 10000 milliseconds" when the phone paused
  background work. Rendering now keeps the CPU awake, tolerates pauses and retries once.
- The My Wave card only showed up after scrolling the library up.
- A long sung line in the player ran off the edge of the screen.

## 0.3.1 — 2026-10-16

### Changed
- Lyrics are translated with Yandex Translate first (reachable from Russia without a VPN); Google is the fallback.
- The Original · Both · Translation switch is a compact centred control that hides after 3 seconds and comes back
  when you touch the lyrics. Under it you see what's going on: translating, already in your language, or why it failed.
- In lyrics videos lines change smoothly: the current one grows and lights up, the previous one dims, the column
  glides without jumps; before the song starts, the first line waits below the centre and eases in.

### Fixed
- After swiping the player down, the library flashed blurred for half a second.

## 0.3.0 — 2026-10-16

### New
- **Track videos**: render a whole track to MP4 — the audio straight from the file through your EQ, ReplayGain and limiter
  (no microphone, no noise), the player's visualiser and either the cover or the synced lyrics scrolling along.
  Vertical 9:16 and horizontal 16:9, rendered in the background with progress, saved to Movies/Palimpsest.
- **Language**: English and Russian, switchable in Settings (or in Android's per-app language settings).
- **Themes**: system, dark, AMOLED black and light.
- **Storage**: how much music, old versions, the streaming cache, covers, translations and backups take, with cleanup
  buttons and a streaming cache limit.
- **Lyrics from NetEase** (synced) and **Genius** (plain) besides LRCLIB and Yandex; synced lyrics are looked for in every source first.
- **Self-update from GitHub**: a daily check, a notification, download and install over the current version.
- **Share the file**: besides the card, send the track itself, or both.
- **Download notification** shows the track and its progress, with Skip and Stop buttons.

### Changed
- Faster animations: screens rise and come into focus over a blurred, dimmed screen and drop down when closed; tabs
  cross-fade; the library blurs while the player slides over it.
- The share card's background is the blurred cover tinted with the track's colour instead of a gradient.
- Lyrics are translated into the app's language, in three modes: Original, Both (the translation under each line)
  and Translation; the choice is remembered. A second translation endpoint takes over when the first is rate-limited.
- The artist page buttons share the row (the «Radio» label used to wrap letter by letter on narrow screens).
- Licensed under GPL-3.0; releases are signed with a permanent key.

### Fixed
- My Wave and stations started from the tuning sheet failed with "rememberCoroutineScope left the composition" /
  InterruptedIOException: closing the sheet cancelled the start. Cancellations are no longer reported as errors.
- «Download» and «Add to playlist» in the track menu could be cancelled silently when the menu closed.
- Skipping or stopping a download no longer leaves temporary files behind.
- Dates were always formatted in Russian.

## 0.2.0 — 2026-10-16

- My Wave and radio from Yandex, wave tuning and activity stations, an offline wave from downloads.
- Yandex artist pages, albums and similar tracks; tracks with several artists are split into individual artists.
- A/B version comparison, «Replace with FLAC», duplicate finder, cover finder, album-wide tag editing.
- New release notifications, smooth transitions between tracks, Android Auto, lyrics translation,
  Wrapped-style stories, a «now listening» share card, backups.
- Errors explained in plain words with a journal and crash reports; liked tracks download right away; sync every 3 hours.

## 0.1.0 — 2026-10-15

The first version: a local-first library that understands Murglar's layout, a Media3 player with a 10-band EQ,
AutoEQ, ReplayGain and a spectrum visualiser, synced lyrics, track version history, a tag editor, Yandex Music,
YouTube Music and Spotify import, listening history, smart playlists, ListenBrainz scrobbling and a desktop preview.
