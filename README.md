# Money Balancer

An Android app for tracking your own spending, made for a student in Sri Lanka. Type an amount, tap a
category, done. It also reads bills from a photo, listens to spoken entries, and works out the category
by itself. Everything stays on the phone: no login, and the app has no internet permission.

| Home | Add | Scan | Budgets | Settings | Dark |
|---|---|---|---|---|---|
| ![Home](docs/light-home.png) | ![Add](docs/add-typed.png) | ![Scan](docs/scan-good.png) | ![Budgets](docs/light-budgets.png) | ![Settings](docs/settings.png) | ![Dark](docs/dark-summary.png) |

The figures in these pictures are made up.

## What it does

- **Add in two steps.** "Add entry" opens on the number pad. Type the amount and tap a category: it is
  saved, with an Undo. Or type it all on one line, such as `bus 50` or `lunch 400 yesterday`.
- **Scan a bill.** Reads the amount, date, time and shop from a photo, then lets you check them.
- **Say it.** "Three hundred and fifty for lunch."
- **Sorts by meaning.** Says why it chose a category, and remembers when you change it.
- **What is left for today**, from the money you have and the days it has to last.
- **Monthly limits** for each category, and a monthly summary.
- **Daily reminder** around 8 pm. Change the time or turn it off in Settings.
- **App lock** with fingerprint, or the phone's own PIN.
- **Pages stretch out of the tile you tap.** Pull a page down with a finger to put it back. Swipe sideways
  between Home, Budgets and Summary.

## Install

Build it (below), or use a ready APK: `arm64-v8a` for almost every phone since 2017, including the Redmi
Note 11. Open the file on the phone and allow "Install unknown apps" when Android asks. Android 8 or later.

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

### Signing

An update installs over the old app only when both are signed with the same key. The release key is **not in
this repository**. Put its two files here before building a release:

```
release-key/money-balancer.jks
release-key/keystore.properties
```

Keep a copy somewhere safe. If the key is lost, the app can't be updated without uninstalling it, which
deletes its data. Without these files `assembleRelease` makes an unsigned APK. Raise `versionCode` in
`app/build.gradle.kts` for each release.

## How the code is laid out

Everything is under `app/src/main/java/com/moneybalancer/app`.

| Folder | What is in it |
|---|---|
| `model/` | An entry (`Txn`), its `Category`, a `Budget`. To add a category, start in `Category.kt`. |
| `data/` | The database (Room). |
| `logic/` | Sums and text reading, with no Android in it: `MonthReport`, `QuickEntry` (one-line entries), `ReceiptParser` (bills), `SpokenNumbers`, `Money`. |
| `sorter/` | Works out the category. Start in `CategorySorter.kt`. |
| `scan/`, `voice/` | Photo to text, speech to text. |
| `reminder/`, `lock/`, `settings/` | The 8 pm reminder, the fingerprint lock, saved choices. |
| `ui/` | The screens, one folder each. `ui/theme/Theme.kt` holds every colour, shape and text style. |
| `MoneyViewModel.kt` | Between the screens and the data. |
| `ui/motion/` | How pages stretch open and are pulled closed. |
| `ui/MoneyAppUi.kt` | Which screen is open. |

Money is stored as whole cents, never as decimals.

### How a category is chosen

1. If the same note was used before, the last choice is used again.
2. Otherwise a small language model
   ([all-MiniLM-L6-v2](https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2), 22 MB) turns the note
   into numbers that stand for its meaning. The closest of 1,205 built-in examples and your own past entries
   vote; your own count double.
3. If no category gets a clear share of the votes, the app says it isn't sure and puts the likeliest first.

To teach it more, add lines to `tools/sorter/examples.txt` and run `tools/sorter/build_sorter.py`.

### How a bill is read

ML Kit finds the text on the phone. `TextReader` undoes the tilt of the photo, and `ReceiptParser` looks for
the total, date, time and shop. When it finds no line marked as a total, it says so. The photo is then deleted.

### Colours

| | Light | Dark |
|---|---|---|
| Background, cards | `#F4F2EC`, white | charcoal |
| Main | forest `#12312A`, green `#1E7D58`, mint `#D8EEE2` | lighter steps of the same |
| Attention only | peach `#D97435` | `#DB7638` |

Green means fine, or a main action. Peach means a limit is close or passed. The ring chart is the one place with
more hues; its set was checked for colour-blind readers, so keep the order.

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

**Categories.** On 230 notes the sorter had never seen, its first choice was right for 80%, and the right category
was among its first four for 94%. It filled in a wrong category for 7%; otherwise it said it wasn't sure.

**Bills.** On 40 made-up bill photos with shops and wording it had not been tuned on (`make_bills.py unseen`), read on
an emulator, it got every amount, date and time right, and 37 shop names. The three misses, all one photocopy shop, led
to a fix. Real paper bills have not been scored yet, so check the amount before saving.

## Privacy

- The app has no internet permission, so it can't send anything. It is left out of phone backups too.
- Voice uses the **phone's own speech service** (usually Google's), which is a separate app. From Android 12 the
  on-device one is used where the phone has it. Otherwise it is asked to work offline, but it may use the internet.
- With the app lock on, screenshots are blocked and the recent-apps picture is blank.

## Not there yet

- No backup or export. Uninstalling the app, or losing the phone, loses the entries.
- Bills and voice are read in English only.

## Licences

Manrope font: SIL Open Font License. Material Symbols icons and the all-MiniLM-L6-v2 model: Apache 2.0. ONNX Runtime:
MIT. The texts are in `third_party/`. ML Kit is used under Google's ML Kit terms.
