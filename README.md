# Zelu

A private, personal expense and income tracker for Android. It reads your
bank and UPI SMS directly on the phone, categorises spending and income, and
keeps everything local — nothing is uploaded.

Native Android app written in Kotlin with Jetpack Compose.

## What's here

`app/src/main/java/com/koolicream/zelu/`

- Reading messages
  - `SmsReader.kt` — reads the SMS inbox.
  - `SmsReceiver.kt` — captures new SMS as they arrive, even when the app is closed.
  - `Parser.kt` — turns bank/UPI SMS into transactions (amount, debit/credit, date, payee, account, reference).
    Its other parts are in their own files: `ParserScreen.kt` (which messages are not payments), `ParserSenders.kt`
    (which senders and links are trusted), `ParserAccounts.kt` (which account), `ParserDates.kt`, `ParserMerchants.kt`
    (known merchants), `ParserPayees.kt` (cleaning payee names), `ParserReminders.kt` (bill reminders),
    `ParserMandates.kt` (AutoPay mandates) and `ParserBalances.kt` (balances and card limits).
  - `Classifier.kt`, `Brands.kt` — income / expense / transfer / refund, and the category.
  - `Ingest.kt` — sender and link checks, parse, classify, store; `rebuild` re-reads everything after a parser change.
  - `Rebuild.kt` — keeps payments whose SMS has left the inbox when everything is read again.
  - `Taught.kt` — message shapes you taught from the Missed SMS list.
- Working out what to show
  - `Reconcile.kt` — joins one account written several ways, counts repeated notices once, pairs refunds with their
    spends and finds transfers between your own accounts.
  - `AccountBook.kt` — the Your accounts screen: which labels are one account, cards, loans.
  - `Analytics.kt` — totals by month, category, day; dates.
- Storage
  - `Storage.kt` — settings in SharedPreferences; payments and your decisions in the database (`Db.kt`, Room/SQLite):
    payments in paise, one-value-per-key decisions as rows (`kv`), other small documents whole (`doc`). Any of the
    files earlier versions kept, found in app storage (from an update, or written by a restored backup), is taken into
    the database and kept as `<name>.imported`; backups and undo still use those file names and contents. Payments are
    worked out in three cached stages, each redone only when something it reads changes.
    `StorageAccounts.kt` (accounts, balances, limits), `StorageDues.kt` (reminders, mandates, the fixed plan),
    `StorageMoney.kt` (budgets, splits, lending), `StorageDecisions.kt` (categories, notes, events, names),
    `StorageInbox.kt` (trusted senders, payments added by hand, read stamps) and `StorageFiles.kt` (undo and backup text)
    hold the rest of Storage's reads and writes.
  - `SafeFile.kt` — atomic saves that keep the previous version, and reads that fall back to it.
  - `Backup.kt`, `BackupCrypto.kt` — password-locked backup files in Downloads/Zelu.
- Screens
  - `MainActivity.kt` — the activity, app lock, and `ZeluApp`: start-up, onboarding, and the home pages.
  - `AppState.kt` — the main screen's ViewModel: data read from storage, the pages open over Home, dialogs and
    filters; its actions are in `AppStateDecisions.kt`, `AppStateMoney.kt` and `AppStateInbox.kt`. Where you are is in
    its saved state. What its actions decide is in
    `AppLogic.kt`, and the pages and their back stack in `Page.kt`, so both are tested on the JVM.
  - `MenuDialog.kt`, `MoneyDialogs.kt`, `MessageDialogs.kt`, `SettingsDialogs.kt`, `Dialogs.kt`, `BudgetDialogs.kt`,
    `PaymentDialog.kt` (the payment page) — dialogs.
  - `MainActivity.kt` holds the app; Home is `HomeScreen.kt` and `LedgerView.kt` (with `HomePanels.kt` and
    `LedgerRows.kt`); the menu is `MenuDialog.kt` and `MenuPage.kt`; first run is `Onboarding.kt` and
    `OnboardingScenes.kt`; payee, category and event pages are `DetailPages.kt` and `EventPage.kt`.
  - `LedgerView.kt`, `SpendViews.kt`, `TrendsScreen.kt`, `PayeesView.kt`, `RemindersView.kt`, `CardScreens.kt`,
    `AccountsScreens.kt`, `Onboarding.kt` — pages; `UiKit.kt`, `UiPickers.kt` (tabs, picks, date and time pickers), `UiCharts.kt`, `Visuals.kt` — shared pieces.
    No source file is longer than 500 lines.
- Background: `DueReminders.kt`, `DailySummary.kt`, `WeeklySummary.kt` (daily alarms set through `Alarms.kt`),
  `Notifier.kt`, `ZeluWidget.kt`.

## Tests

`app/src/test` runs on the JVM with every build (parser and its pattern edge cases, classifier, reconcile, the
200-message set, and the main screen's decisions in `AppLogicTest`). `app/src/androidTest`
runs on an emulator (`.github/workflows/device-tests.yml`, on pull requests to main and by hand): the database migration,
taking in older files, and a screen. Lint runs weekly (`lint.yml`).

## Build

`./gradlew testReleaseUnitTest assembleRelease` with the Android SDK installed; the wrapper pins the Gradle version CI uses.

GitHub Actions builds, runs the unit tests and checks the APK asks for no internet access on every push
(`.github/workflows/build-apk.yml`). Release builds are signed with the upload key kept in the repository secrets;
builds from `main` are published as a GitHub release. A build goes to Play only when started by hand with the upload
ticked: internal testing (any branch, no review) or closed testing (main only); see `docs/play-upload.md`.

## Permissions

`READ_SMS` and `RECEIVE_SMS`, used only on-device to read transaction alerts. `POST_NOTIFICATIONS` for payment and
bill alerts, `RECEIVE_BOOT_COMPLETED` to put the daily checks back after a restart. `USE_BIOMETRIC` (added by the
biometric library) for the app lock's fingerprint / face prompt. `WRITE_EXTERNAL_STORAGE` on Android 7-9 only, asked for
when you save a backup or CSV to Downloads/Zelu. No internet permission.
