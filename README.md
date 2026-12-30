<img src="docs/logo.png" width="96" alt="">

# Money Balancer

An Android app for tracking your own spending, made for one person in Sri Lanka. Type an amount, tap a
category, done. It also reads bills from a photo, listens to spoken entries, adds regular payments by itself
and works out the category. Everything stays on the phone: no login, no account. It goes online only when you
press "Check for updates".

| Home | Routines | Analyzer | Weeks and months | Plan ahead | Budgets |
|---|---|---|---|---|---|
| ![Home](docs/light-home.png) | ![Routines](docs/light-routines.png) | ![Analyzer](docs/light-analyzer.png) | ![Weeks and months](docs/charts.png) | ![Plan ahead](docs/light-plan.png) | ![Budgets](docs/light-budgets.png) |

| Compare | Calculator | Add | Koko | Settings | Dark home | Dark analyzer |
|---|---|---|---|---|---|---|
| ![Compare](docs/compare.png) | ![Calculator](docs/calculator.png) | ![Add](docs/add-typed.png) | ![Koko](docs/koko.png) | ![Settings](docs/settings.png) | ![Dark home](docs/dark-home.png) | ![Dark analyzer](docs/dark-analyzer.png) |

![A scanned bill](docs/scan-good.png)

The figures in these pictures are made up.

## What it does

**Adding**

- **Add in two steps.** The orange button opens the number pad. Type the amount and tap a category: it is
  saved, with an Undo. Or type it all on one line, such as `bus 50` or `kema 400 yesterday`. Singlish works.
- **Quick buttons** for what you buy often (Bus, Petrol, or your own). One tap adds it with the last amount.
- **"Same as usual today?"** What you add on most days at about the same time and price, such as the bus, lunch or
  tea, is offered once that time has passed. One tap adds it all. Untick or change what was different, or say "Not today".
  Transport on a weekday morning is named "Bus to office", in the evening "Bus home", by your real times.
- **Scan a bill.** Reads the amount, date and time, and sums the bill up in one line, such as "Breakfast at
  Lagoon View Family Restaurant". You check it before it is saved.
- **Say it.** "Three hundred and fifty for lunch."
- **HNB messages**, if you turn them on: when the bank texts you about a payment, a notification pops up, also while
  the app is closed. A shop it knows needs one tap on Add. Otherwise the form opens with the amount filled in, and what
  you answer is remembered for that place. Until you add a payment or leave it out, it is asked again each time you
  open the app. Codes and adverts are skipped, and nothing is counted twice.
- **Your bank accounts.** The app finds them in HNB's messages and shows what is in each one, and the total as
  "My money". You name them and say which is for saving, which gets the salary and which has the card. Tap one to see
  what came and went. Money moved between your own accounts counts as moved, not as spent. So does cash from an ATM;
  only the bank's fee is added as spending, and Home shows how much of the cash you haven't noted yet.
- **Payments that may not be yours.** You get a warning when an app or subscription that isn't in your routines takes
  money, when HNB refuses a payment, when something is paid abroad, when the same amount goes again after a month, and
  when money leaves your savings. Say it's yours, make it a routine, or call HNB. A place you said yes to isn't asked again.
- **Nothing half typed is lost.** Leave the app in the middle of an entry, and it asks next time whether to go on.
- **Home screen widget** with this month's spending, Scan, Say it and your quick buttons. One tap adds, without
  opening the app, and offers Undo. Amounts are hidden while the app lock is on. Holding the app's icon shows the same shortcuts.

![The widget](docs/widget.png)

**Payments that come back**

- **Routines:** Wi-Fi, phone, a subscription, the gym, the train season. Each one adds itself on its date and sets the next.
- **Koko:** the full price once, and each of the three rounds comes off only on its own date.
  A screenshot of the buy, picked in the app or shared from Koko, fills in the shop, the price and the three dates.
- What is still to come this month is already kept out of what is "left for today".

**Seeing and planning**

- **What the month has cost so far**, today, on an average day, and against the same day last month. Income is
  optional: add the money you have and Home also says what is left for today.
- **Look back:** any dates, any mix of categories, as bubbles, bars and months, with a few plain findings.
  The bars of the last 7 days and of a month's weeks are split by category; a tick puts the week or month before
  beside them, faded.
- **Plan ahead:** next month's income, fixed payments and usual amounts. Change them, then use them as limits.
- **Monthly limits** marked OK, Close or Over.
- **Compare ways to travel:** what each way costs a month, which one is cheapest, and by how much. "Now" starts with
  a normal day from your own entries. Tap a value, or hold and drag it onto a way: your usual prices, a train season,
  or petrol by the km. Set how many days a month count. Everything saves itself, with an Undo.
- **Calculator** with the same values to tap or drag in, one-tap "× 30 days", and every sum kept. A sum with a name
  becomes a value too.

**Looking after itself**

- **Backup** every day to a folder you choose, as a text file you can read. Restore it, or save a table for Excel.
- **Updates** from Settings: it shows what is new and downloads it in the background, with the progress in a
  notification. Only what changed is downloaded, mostly a few MB of the 52. A lost connection goes on where it
  stopped. It makes a backup before installing.
- **Daily reminder** around 8 pm, **app lock** with fingerprint, light and dark, and a different vibration for each
  kind of touch, which can be turned down or off.

## Install

Take the newest file from [Releases](https://github.com/VenujaNilaweera/money-balencer/releases): `arm64-v8a` for
almost every phone since 2017, including the Redmi Note 11. Open it on the phone and allow "Install unknown apps"
when Android asks. Android 8 or later. After that, use Settings, "Check for updates".

Android is careful with apps from outside the Play Store that ask to read messages. If it blocks the HNB switch, open
the app's info page, tap the three dots and choose "Allow restricted settings". Play Protect may also ask for a scan.

On Xiaomi, Redmi and Poco phones, turn on **Autostart** for the app, or MIUI may stop the reminder.
Settings in the app has a shortcut.

## Build

Open the folder in Android Studio and press Run, or:

```
./gradlew installDebug       # on a connected phone; installs as "Money Balancer dev", beside the real app
./gradlew assembleRelease    # app/build/outputs/apk/release
```

Android Studio writes the location of the SDK to `local.properties`. Without Studio, create that file with
one line, `sdk.dir=C\:\\path\\to\\Sdk`. Java 17 or later is needed.

### Releasing: push to `main`

`.github/workflows/release.yml` runs on every push to `main` that changes more than documentation. It runs the tests,
builds, signs, checks the signature, and publishes a release. The app finds it under "Check for updates".

- The version is `1.1.` and the number of the run. For a bigger step, change `1.1` in `app/build.gradle.kts`.
- `tools/make_patch.py` compares the new version with the last five and adds a small file for each. The app downloads
  that, puts the new version together from the installed one, and checks that it is the published file, byte for byte.
  From an older version, or if anything doesn't fit, it downloads the whole app.
- "What's new" in the app is the list of commit titles since the last release, so write them for a reader.

### Signing

An update installs over the old app only when both are signed with the same key. The release key is **not in
this repository**. GitHub has it as the secret `SIGNING_KEY`. To build a release on a computer, put its two files here:

```
release-key/money-balancer.jks
release-key/keystore.properties
```

Keep a copy somewhere safe. If the key is lost, the app can't be updated without uninstalling it, which
deletes its data. Without these files `assembleRelease` makes an unsigned APK.

## How the code is laid out

Everything is under `app/src/main/java/com/moneybalancer/app`.

| Folder | What is in it |
|---|---|
| `model/` | An entry (`Txn`), its `Category`, a `Budget`, a `Routine`, a `KokoRound`, a bank `Account`, a `BankMessage`, a half-typed entry (`Draft`). To add a category, start in `Category.kt`. |
| `data/` | The database (Room), and how an older one is brought up to date. |
| `logic/` | Sums and text reading, with no Android in it: `MonthReport`, `Analysis` (look back, plan), `Planned` (routines, Koko), `Habits` (what is usual, repeats), `QuickEntry`, `ReceiptParser` and `BillTitle` (bills), `Compare` and `Sum` (the calculator), `Money`. |
| `Bookkeeper.kt` | What happens without a tap: booking what is due, reading messages, the daily backup. |
| `MoneyViewModel.kt`, `MoneyActions.kt` | Between the screens and the data. |
| `sorter/` | Works out the category. Start in `CategorySorter.kt`. |
| `scan/`, `voice/` | Photo to text, speech to text. |
| `widget/` | The home screen widget and the shortcuts on the icon. |
| `bank/`, `backup/`, `update/` | HNB's messages and noticing them while the app is closed, the accounts (`Accounts.kt`) and warnings (`Warnings.kt`), the backup file, new versions from GitHub (`Patch.kt` for the small ones). |
| `reminder/`, `lock/`, `settings/` | Notifications, the fingerprint lock, saved choices. |
| `ui/` | The screens, one folder each. `ui/theme/Theme.kt` holds every colour, shape and text style. |
| `ui/MoneyAppUi.kt` | Which screen is open. |
| `ui/bar/`, `ui/motion/`, `ui/feel/` | The floating glass tabs, how pages stretch open, the vibrations. |

Money is stored as whole cents, never as decimals.

### How a category is chosen

1. If the same note was used before, the last choice is used again.
2. Otherwise a small language model
   ([all-MiniLM-L6-v2](https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2), 22 MB) turns the note
   into numbers that stand for its meaning. The closest of 1,366 built-in examples and your own past entries
   vote; your own count double.
3. If no category gets a clear share of the votes, the app says it isn't sure and puts the likeliest first.

To teach it more, add lines to `tools/sorter/examples.txt` and run `tools/sorter/build_sorter.py`.

### How a bill is read

Two small models, [PP-OCRv6](https://github.com/PaddlePaddle/PaddleOCR) small (22 MB), run on the phone: one finds the
lines of text, the other reads them. They take memory only while a bill is being read. `BillReader` straightens the
photo, `ReceiptParser` looks for the total, date, time and shop, and `BillTitle` names the bill. When it finds no line
marked as a total, it says so. The photo is then deleted. `tools/reader/build_reader.py` makes the model files.

### Colours

| | Light | Dark |
|---|---|---|
| Background, cards | cream `#F6F2E8`, white | charcoal |
| Main | forest `#12312A`, mint `#D8EEE2` | lighter steps of the same |
| The open tab and the main button | matte orange `#BF5520` | the same |
| Limits | OK green, Close amber, Over red, always with the word | lighter steps |

On charts every category has one matte colour of its own, the same everywhere (`categories` in `Theme.kt`). White text
is readable on all of them. Ten colours can't be told apart by everyone, so a symbol or a name always stands with them.

The blurred glass needs Android 12. Older phones get a see-through bar instead.

## Tests

```
./gradlew testDebugUnitTest               # logic, sorter with the real model, whole flows, screenshots
python3 tools/bills/make_bills.py         # draws 40 bill photos
./gradlew connectedDebugAndroidTest       # reads them on a connected phone or emulator
```

Screenshots of every screen land in `app/build/screens`, with single frames of the page movement
(`stretch-*.png`, `pull-*.png`).

Release builds are shrunk, which can break things that work in a debug build (reading bills did once). After
changing a library, scan a bill in the release build too. What must be kept is listed in `app/proguard-rules.pro`.

### How well it does

**Categories.** On 230 notes the sorter had never seen, its first choice was right for 79%, and the right category
was among its first four for 95%. It filled in a wrong category for 9%; otherwise it said it wasn't sure.

**Bills.** On 104 real receipts from the public SROIE set, none of them used for tuning, it got 93 totals and 98 dates
right. Ten totals were wrong without a warning. On 35 of those receipts, the reader used before (ML Kit) got 27 totals and this one 32. On 15 real Sri Lankan bills it
got 13 totals and 12 dates; those helped with tuning. The misses are mostly handwriting, so check the amount before saving.

## Privacy

- The app goes online in one place only, `update/Updater.kt`: it asks GitHub for the newest release when you press the
  button, and downloads it. Nothing about you is sent.
- HNB's messages are read only if you turn that on, only from HNB, and only the payment, the balance
  and the last two digits of the account are kept, not the text. The app has no way to move money or stop a payment.
- Backups are plain text in the folder you choose. Whoever can open that folder can read them.
- Voice uses the **phone's own speech service** (usually Google's), which is a separate app. From Android 12 the
  on-device one is used where the phone has it. Otherwise it is asked to work offline, but it may use the internet.
- With the app lock on, screenshots are blocked and the recent-apps picture is blank.

## Not there yet

- Bills and voice are read in English only.
- Only HNB's messages are understood. A new kind of message may be missed, and the wording for refused payments is a guess.
- For a payment in dollars, the rupees are worked out from the balance before and after. Without a balance you type them.
- A warning comes with HNB's message, so after the bank has decided. The app can't see a payment coming.

## Licences

Manrope font: SIL Open Font License. Material Symbols icons, the all-MiniLM-L6-v2 model and the PP-OCRv6 models: Apache 2.0.
ONNX Runtime: MIT. Company logos: [Simple Icons](https://simpleicons.org), CC0. PickMe, Daraz, Dialog, SLT, BOC, Pizza Hut and
Domino's: [Arcticons](https://arcticons.com), CC BY-SA 4.0, with thicker lines. All marks, Koko's too, belong to their owners. The
formats of HNB's messages were learned from [Salli](https://github.com/prabhavalabs/salli), MIT. The texts are in `third_party/`.
