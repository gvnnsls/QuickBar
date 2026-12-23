# QuickBar

QuickBar is a native Android search bar for launching apps, running calculations, converting units and currencies, checking time zones, and looking up words offline. It uses Kotlin and Android Views. It requires Android 8.0 (API 26) or later.

**I vibecoded QuickBar with AI assistance for personal use.** Testing has been limited. Read [Risks and privacy](#risks-and-privacy) before installing it on your phone.

## Open QuickBar

| Entry point | Setup |
| --- | --- |
| App icon | Open **QuickBar**. The preview build is named **QuickBar Native**. |
| Home screen widget | Add the QuickBar widget from your launcher's widget picker. Drag its edges to adjust the width. Tap it to open search over Home. |
| Quick Settings | Edit your tiles and add **QuickBar**. On Android 13 or later, you can also request the tile from **⋯ → Quick Settings tile**. The tile requests an unlock if the phone is locked. |
| Side button | If your phone supports assigning an app to a button gesture, select QuickBar in the phone's settings. The phone controls when you must unlock. |

QuickBar opens full screen by default. Enable **⋯ → Floating window** to open a panel over the current screen. The panel resizes to fit the results above the keyboard. Tap outside to dismiss it. It uses a regular Android activity and needs no overlay permission.

Type up to 128 characters. QuickBar shows up to five results as you type. Tap a result to open an app, run a command, copy an answer, or view a definition. **Enter** or **Done** runs the first available action. **×** clears the field. **⋯** opens QuickBar settings.

## Find and rank apps

An empty field shows up to five apps ranked by successful launches through QuickBar. Ties sort alphabetically. **Reset app ranking** clears the counts.

Search ignores case and accents. Exact tags come first, followed by exact names or aliases, prefixes, partial names, and fuzzy name matches. Launch frequency orders apps within each group.

Open **Favorites, aliases and tags** and choose an app.

- **Favorite** adds a star. Use **Show favorites** or type `favorites`, `favoritos`, or `★` to list favorites.
- **Alias** gives the app another searchable name.
- **Tags** accepts comma-separated terms. Assign the same tag to several apps to find them together. An exact tag match takes priority even over a command. Other matches fill the remaining slots.

Clear an alias or tag field to remove it.

## Commands

| Default input | Action |
| --- | --- |
| `g <terms>` | Search Google. |
| `yt <terms>` | Search YouTube. |
| `maps <place>` | Search Google Maps. |
| `wifi` | Open Android Wi-Fi settings. |
| `settings` | Open Android system settings. |

Change these five keywords under **Search commands**. Use 1–16 characters per keyword. Allowed characters are `a`–`z`, digits, underscores, and hyphens. Each keyword must be unique.

## Calculator and conversions

| Input | Behavior |
| --- | --- |
| `(25 + 15) / 2` | Arithmetic with parentheses, powers (`^`), and scientific notation. |
| `15% of 250`, `150 + 10%` | Calculate a percentage or adjust a value by a percentage. |
| `sin(pi/2)`, `cos(90°)` | Angles default to radians. Add `°` for degrees. Other functions include `tan`, `sqrt`, `abs`, `log` (base 10), and `ln`. Constants include `pi`, `π`, and `e`. |
| `ans * 2` | Reuse the last arithmetic answer you selected in this session. |
| `5 ft 10 in to cm`, `32 F to C` | Convert compatible units. **Units** sets the Metric or US preference for common conversions with no target. |
| `49 min + 13 min` | Combine durations. The result is `1 h 2 min`. |
| `23:30 + 90 min`, `22:00 to 06:00` | Shift a clock time or measure an interval across midnight. |
| `today + 45 days` | Add or subtract days, weeks, months, or years from `today`, `tomorrow`, or a date in `YYYY-MM-DD` format. |
| `1 USD to BRL` | Convert using the rate from the listed provider. Omit the target to use **Currency**, initially BRL. |

Supported units cover length, mass, temperature, area, volume, speed, storage, energy, pressure, angles, fuel economy, frequency, power, and time. See the [unit names and abbreviations](src/main/java/dev/quickbar/search/Measures.kt).

QuickBar supports English and Portuguese input, including decimal commas and conversion words such as `em` and `para`. The interface uses Portuguese when the phone language is Portuguese and English otherwise.

### Time zones

Enter `9 pm UTC to BRT`, `15 BRT to PST`, or `now in Tokyo`. You can also use a numeric offset such as `UTC+05:30`. Both 12-hour and 24-hour input work regardless of display settings. Omit the source zone to use **Time zone**, which defaults to the phone's zone. Without a date, QuickBar uses the current date in the source zone.

For `2026-12-19 10 pm UTC to BRT`, the default result is (-03:00) **19:00** 12-19-26. The fields are the destination UTC offset, local time, and local date. **Date format** switches between `MM-DD-YY` and `DD-MM-YY`. **Time format** switches between 24-hour and 12-hour time with am/pm.

QuickBar shows the preferred interpretation of an ambiguous code first and up to two alternatives. Many codes use fixed offsets. Use a city or region such as `America/Los_Angeles` for date-specific daylight saving rules. QuickBar flags skipped times and can show both occurrences of a repeated time.

### Calculation history

**Calculation history** is off by default. When enabled, selecting an answer copies it and saves the query and result. QuickBar keeps the 20 most recent distinct entries. Type `history`, `histórico`, or `historico` for the latest five. Open **View history** to restore a query, delete an entry, or clear the list. Restoring a query recalculates it. Turning history off deletes saved entries.

## Offline dictionaries

Type `def <word>` to search offline. The commands `define`, `dict`, `dicionário`, `dicionario`, `defina`, and `significado` also work. QuickBar automatically looks up an unmatched single word of at least three letters. Tap a definition to read or copy it.

English is the only bundled dictionary. It acts as a fallback when imported packs have no match. Use `def en <word>` or `def pt <word>` to restrict a lookup to one language. Portuguese requires an imported pack.

1. Open **⋯ → Offline dictionaries**. Choose a system or keyboard language, English, Portuguese, or **Import another language**. Voice and keyboard packs do not supply definitions.
2. Choose a local UTF-8 TSV file with one word and definition per line separated by a tab, or a single-language Wiktextract JSONL file. Gzip is supported. JSONL imports use the first gloss of the first sense.
3. Use **Manage pack** to replace or remove an imported dictionary. Reimporting replaces all entries for that language.

## Appearance and timeout

- **Entry size** changes result text, icons, and row height. Choose Compact, Standard, or Large.
- **Color scheme** changes the panel and widget border. Choose Default, Grayscale, Black and Red, Black and Green, or Black and Orange.
- **Clear text after inactivity** defaults to 20 seconds. Edits and taps in the panel restart the timer. Set 1–86,400 seconds or enter `0` to disable it. Clearing the field leaves history and the clipboard unchanged.

## Risks and privacy

- **Installation.** This is a personal project with limited device testing. Build from source or install only an APK whose origin you trust. Keyboard behavior, panel sizing, accessibility, and shortcuts may vary by device.
- **App usage.** QuickBar queries launchable apps in the current Android profile. It stores app labels, component IDs, launch counts, favorites, aliases, tags, preferences, rate caches, imported dictionaries, and optional history in app storage. Anyone using your unlocked phone may see ranked apps and saved history.
- **Network access.** The [manifest](src/main/AndroidManifest.xml) requests `INTERNET`. Recognizing a currency pair can trigger an HTTPS request **while you type**, including when QuickBar supplies the default target. [AwesomeAPI](https://docs.awesomeapi.com.br/api-de-moedas) receives the currency codes. If needed, QuickBar tries [Frankfurter](https://frankfurter.dev/). Providers can see your IP address. QuickBar calculates the amount locally and sends neither the amount nor the full query.
- **External searches.** Selecting a web, video, or map command passes the search terms to the browser or app handling the link. Dictionary lookups stay offline. QuickBar includes no ads or analytics SDK. Only the optional ChatGPT feature requires an account.
- **Sensitive text.** Your keyboard can process what you type. Copied answers and definitions go to the system clipboard. Avoid entering passwords or other secrets.
- **Accuracy.** Check the source and timestamp on currency results. AwesomeAPI provides a bid quote and Frankfurter provides a daily rate. Cached results can be marked **Stale**. Without a saved rate, a failed request shows **Rate unavailable**. Verify important results, especially rounded values, ambiguous time zones, and numbers with thousands separators.
- **Data loss.** Android backup is disabled in the manifest. Clearing app storage or uninstalling can erase settings, history, ranking, and imported packs. Keep the original dictionary files.

## ChatGPT (experimental)

1. Open **⋯ → ChatGPT → Continue with ChatGPT**. Sign in through the system browser. Review the separate request to use your plan. Return to QuickBar after the browser confirms the redirect.
2. Type `ai <question>` and tap **Send to ChatGPT** or press **Done**. The prefix `ai` is reserved. Reassign any older search command using that keyword. The 128-character field limit includes the prefix.
3. Read the reply in a dialog or tap **Copy**. Each question starts a separate request. QuickBar uses the first listed model available to the active account.
4. Use **⋯ → ChatGPT** to add an account, reconnect a saved account, or sign out. Signing out clears local tokens and attempts to revoke the session. Saved account labels and registration IDs remain for reconnecting. You can also disconnect QuickBar in ChatGPT settings.

QuickBar uses [OpenAI's open-source login flow](https://developers.openai.com/siwc/token-sharing-open-source/sign-in). Plan access depends on eligibility and permission. Requests count toward your plan and may consume credits if you enable them in ChatGPT. QuickBar has no API key fallback. Live sign-in and model access still need testing on a phone.

The browser returns to a temporary listener on the phone's loopback address. QuickBar encrypts account details and tokens using an Android Keystore key. OpenAI receives the submitted question and connection metadata. QuickBar sends no prompts while typing and attaches no app list, clipboard contents, or history. It requests `store: false` and keeps AI responses out of calculation history. Review [data handling](PRIVACY.md) before use.

## Build and install

Use JDK 17 or 21, Android SDK Platform 36, and Build Tools 36.0.0. Set `ANDROID_HOME` to the SDK directory. The Gradle wrapper and English dictionary are included.

Run the tests, lint checks, and preview build from the project root in PowerShell.

```powershell
.\gradlew.bat testDebugUnitTest lintRelease assemblePreview
```

On macOS or Linux, use `sh ./gradlew` in place of `.\gradlew.bat`. Transfer `build/outputs/apk/preview/QuickBar-preview.apk` to your phone and open it to install.

The preview uses the local debug signing key and a separate package, `dev.quickbar.search.nativepreview`. It can coexist with the original `dev.quickbar.search` installation. Each has separate data. Keep the same signing key to update an existing installation.

Use `assembleDebugAndroidTest` to build the Android test APK. The `assembleRelease` and `bundleRelease` tasks produce unsigned artifacts. Use your own signing key for distribution.

## License

QuickBar's original source code is available under the [MIT License](LICENSE).

The bundled English dictionary is derived from [Open English Wordnet 2025](https://en-word.net/) by the Open English Wordnet Community, based on Princeton WordNet, under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). QuickBar extracts definitions, groups senses, normalizes search keys, and compresses the index. See the [attribution](src/main/assets/dictionaries/en.txt) and [index builder](tools/pack_dictionaries.py).
