# QuickBar data handling

QuickBar reads launchable apps in the current Android profile through a targeted launcher query. It keeps icons and launch targets in memory. App labels and component IDs are cached in private app storage and refreshed when the installed app list, APK paths or locale change. Successful launch counts, favorites, aliases, preferences, rate caches and any enabled history stay in app storage. Launches outside QuickBar are not counted. Reset ranking and clear history in settings. History records up to 20 distinct confirmed calculations or conversions. Disabling it clears saved history.

Dictionary queries stay local. Only English fallback definitions ship in the APK. No lookup is sent to a web service or external dictionary app. The language picker uses the configured system and keyboard locales. Additional packs are imported into the private database from a user-selected local file. Removing a pack deletes those local entries. Tags are part of the private options store. The text reset timeout clears the search field independently of the optional history.

The app has Internet access. Once a currency pair is recognized, it sends currency symbols over HTTPS to [AwesomeAPI](https://docs.awesomeapi.com.br/api-de-moedas) and, if needed, [Frankfurter](https://frankfurter.dev/). This includes using a default target currency. The amount and full query stay on the device. Providers receive normal connection metadata such as the IP address. No API keys are shipped. Public redistribution rights have not been confirmed.

Web, video and map commands pass the entered search terms to Google or YouTube when selected. Tapping a result to copy it writes to the system clipboard. The keyboard and other apps are subject to their own privacy policies. QuickBar includes no analytics SDK or advertising. Android backup is disabled. Clearing the app's storage removes local data.

## Optional ChatGPT access

Sign-in opens OpenAI in the system browser. QuickBar supplies a random installation identifier and requests identity, email, profile and plan access. A temporary listener accepts the browser redirect only on 127.0.0.1. Account labels, account identifiers, and credentials are encrypted in private storage with a key held by Android Keystore. The account menu can display email addresses on an unlocked phone.

Submitting an `ai` command contacts OpenAI to retrieve available models and send the question. QuickBar can renew credentials for that request. OpenAI sees connection metadata, including your IP address. Each prompt stands alone. QuickBar requests no response storage and does not save the exchange to history. Provider processing is subject to [OpenAI's privacy policy](https://openai.com/policies/privacy-policy/).

Sign out of each account to remove its local tokens and request session revocation. If revocation fails, disconnect the app in ChatGPT settings. Clearing app storage removes saved account mappings too, but cannot revoke remote access.
