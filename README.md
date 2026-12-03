# Herald

Personal Android app that reads Notion pages aloud. Fully free: it uses the Notion API with a personal integration token and Android's built-in text-to-speech.

## Install

Download `Herald.apk` from the latest release on your phone and open it:
https://github.com/guilnunes/Herald/releases/latest/download/Herald.apk

Every push to `main` builds, tests, signs and publishes a new release with GitHub Actions.

## First run

1. Create an internal connection named Herald at https://www.notion.so/profile/integrations (Notion now calls integrations "connections"; choose Internal / API token, not OAuth; capabilities: only Read content, no user information) and copy its secret (Internal Integration Secret or Installation access token).
2. In Notion, on each top-level page you want to hear: ••• › Connections › Herald. Pages inside it are included.
3. Open Herald and paste the secret.

## Features

- Search any connected page, or share a page from the Notion app to Herald. Shared links go into the library (several links at once work too).
- Library, Playlists and Search tabs. Build playlists by hand (reorder, remove), or turn any Notion page into a playlist of the pages it links to (mentions, links, link-to-page blocks and child pages, tables included). That playlist follows the Notion page: edit the page, then tap Sync.
- Playing a playlist: before each page Herald says what comes next and how long it takes, then asks Read or Skip.
- Plays with the screen off, with controls on the lock screen, notification, headphones and Bluetooth.
- Speed control, skip by paragraph or by section, tap any paragraph to jump there.
- Own reading view: page title, current section and completion percentage always on top; current sentence highlighted and the word being spoken highlighted word by word. The view scrolls to keep the spoken word on screen; scrolling by hand pauses that for 4 seconds. Voices that send no word positions fall back to the sentence highlight, with the scroll following an estimate of the spoken position.
- Tap the current section to pause and pick another section.
- Pauses and asks before:
  - tables: Summarize or Skip. The summary is built on the phone, no AI model: what the table is about (its heading, what it compares and on which points) and the takeaways computed from the cells (number ranges and which rows hold them, yes and no splits, repeated values, date spans, blank cells). Tables of long free text get the purpose and rows only; tap a row to hear it in full. Optional smart table summaries (Settings › Smart table summaries): download Qwen3 0.6B (347 MB, Apache 2.0, Wi-Fi only) and it runs on the phone, opening each summary with two or three sentences on what the table is about; Herald's computed takeaways always follow, and Herald's own summary is used whenever the model is off, missing or its reply names a figure that isn't in the table;
  - child pages: Read or Skip, with estimated listening time; after a child page it announces that it is going back to the parent page and section;
  - code blocks: Read or Skip.
- Offline copies of every opened page, refreshed when the page changed in Notion; remembers where you stopped.
- English voice by default, PT-BR toggle per page.

## Code map

- `data/NotionApi.kt`: REST client (search, page, block children, retries on rate limit).
- `data/ScriptBuilder.kt`: turns Notion blocks into a flat reading script with sections.
- `data/TableSummary.kt`: spoken table summaries (purpose and computed takeaways) and row reading.
- `smart/`: the optional on-device table summary model (`SmartSummaries.kt`: download, check, run with LiteRT-LM; `SmartPrompt.kt`: prompt and reply checks).
- `data/Repository.kt`: recursive fetch, offline cache, saved pages, preferences.
- `player/Engine.kt`: sentence-by-sentence TTS engine, gates, child page stack, progress.
- `player/PlaybackService.kt`: foreground media service, media session, lock screen controls.
- `ui/`: Compose screens (setup, home, reader).

## Build locally

```
./gradlew testReleaseUnitTest assembleRelease
```

Key screens (Armature Design Appraisal, RUN-35 S2): `./gradlew recordRoborazziDebug` writes PNGs to `app/build/screenshots/` (setup, home, settings; phone, large phone, tablet; light, dark; font 100% and 200%). On main and `variant/*` the Screenshots workflow publishes them to the pre-release `screens-<branch>`.

Release signing reads `HERALD_KEYSTORE_PATH`, `HERALD_KEYSTORE_PASSWORD`, `HERALD_KEY_ALIAS` and `HERALD_KEY_PASSWORD`; without them the build is signed with the debug key.
