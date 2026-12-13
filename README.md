# reBooxable

*Design by Intelligent Storage using Claude Opus 5.5, Effort: High*

<img src="docs/icon.png" width="96" alt="reBooxable icon">

A calm, paper-tablet-style home screen for BOOX e-ink tablets. reBooxable shows
your BOOX Notes notebooks (with thumbnails drawn from your handwriting) and your
books as one grid, in folders that combine BOOX Notes folders and BOOX Library
bookshelves. The BOOX apps are still one tap away in the side menu, and every
other app is one swipe away.

The idea started from wanting the BOOX home screen to feel more like the
reMarkable's: just your notebooks and books, large, with nothing else in the way.

> **Unofficial.** reBooxable is an independent, free, open-source project. It is not
> made by, affiliated with, or endorsed by Onyx International (BOOX) or
> reMarkable AS. BOOX and reMarkable are trademarks of their respective owners.
>
> It was developed and tested on a **BOOX Note Air6 C** (Android 16, firmware
> 4.3.1). It works with BOOX Notes and the BOOX Library in ways BOOX doesn't
> document, so other models or a firmware update may break parts of it. If
> something doesn't work, please open an issue with the diagnostics file (see
> **Diagnostics** below).

## 1. Install it

**Easiest:** download the latest `reBooxable-x.y.z.apk` from the
[Releases](https://github.com/Intelligent-Storage/reBooxable/releases) page. Copy it
to the tablet (BooxDrop, USB or email), open it from **Storage** and tap
**Install**. If Android asks, allow installs from that app.

**From source:**

1. In Android Studio, choose **File > Open** and pick this `reBooxable` folder.
2. Wait for **Gradle sync** to finish. The first time, it downloads the Android
   libraries, which can take a few minutes. If Android Studio offers to install a
   missing SDK platform (Android 15 / API 35), accept.
3. Choose **Build > Build App Bundle(s) / APK(s) > Build APK(s)**. The file is
   `app/build/outputs/apk/debug/app-debug.apk`.
4. Install it as above, or turn on **USB debugging** on the tablet (**Settings >
   About**, tap the build number 7 times, then turn it on in developer options),
   connect the cable and press **Run ▶**.

If Android Studio suggests upgrading the Android Gradle Plugin or Kotlin, you can
say no. The project is pinned to versions that are known to work together.

## 3. First run

1. Open **reBooxable**. It asks for **All files access**. Tap **Allow access** and
   turn on the switch for reBooxable, then press Back.
   reBooxable never edits BOOX Notes' data files itself: changes to notebooks and
   bookshelves are made by BOOX Notes and the BOOX Library. Renaming or deleting a
   book changes the book file.
2. Make it your home screen. Open Android **Settings** and search for
   **Home app** or **Default launcher** (on BOOX it is usually under
   **Apps > Default apps**), then pick **reBooxable**. You can also press Home
   and choose reBooxable with **Always**.
3. Make sure BOOX doesn't freeze it: **Settings > Apps > Freeze settings**, and
   check that reBooxable isn't on the freeze list.

To switch back to the BOOX home screen later, either change the Home app setting
again, or open **☰ > All apps** and tap the BOOX entry under **Home screens**.

## How it works

- **☰ menu:** My files, Notebooks, Books and Favorites. Below that are the BOOX
  apps (Notes, Library, Calendar Memo, Store, Storage), All apps, and Settings.
- **Tap a notebook:** opens that notebook in BOOX Notes, ready to write.
- **Notebook:** starts a new notebook (named with today's date) straight in
  the writing screen. Rename it in BOOX Notes as usual.
- **🔍:** searches every notebook, book, folder and bookcase by name.
- **Size slider** (bottom right, in grid view): sets the thumbnail size. The grid
  fits as many per row as it can and remembers your choice.
- **Folder path:** inside folders, the top shows where you are, e.g.
  "My files › Journal › 2021". Tap an earlier part to jump back to it.
- **Updates by itself** when files are added, removed or copied over USB.
- **Sort menu:** Last modified, Last opened, Alphabetical, File size, and
  Grid view or List view.
- **Hold** a notebook or book for Favorites, **Move to…**, **Rename**,
  **Delete** and **Select**. BOOX Notes does the renaming of notebooks. Deleted
  items go to the **Trash** (see below).
- **Select:** after choosing Select, tap items to add or remove them, then use
  **Move to…** or **Delete** in the top bar for all of them at once. **✕** stops
  selecting.
- **About:** tap the name and version at the bottom of the ☰ menu.
- **Trash** (☰, just above Settings): notebooks in BOOX Notes' recycle bin and
  books in the BOOX Library's recycle bin, the same ones those apps show. Tap an
  item to **Restore** it (it goes back to its folder) or **Delete for good**;
  **Restore all** and **Empty trash** do everything at once. A book the BOOX
  Library hasn't seen yet can't go to the recycle bin, so deleting it removes the
  file permanently (reBooxable says so first).
- **Swipe right** on the home screen to open **Calendar Memo** (its own swipe
  brings you back). **Swipe left** for the **Apps** page: every app as pages of
  icons, with your pinned apps on top. Hold an app to pin or unpin it, open its App info, or uninstall it (apps you installed only; Android asks to confirm). Swipe
  right on the first Apps page (or tap the arrow, or press Home) to come back.
  The three dots in the bottom strip are Calendar Memo, My files and Apps; tap
  one to go there.
- **Folders** combine BOOX Notes folders and BOOX Library bookshelves: a Notes
  folder and a bookshelf with the same name and place (capital letters and extra
  spaces don't matter) show as one folder holding both notebooks and books.
  Folders can contain folders. Each notebook or book lives in exactly one folder.
- **Folder** (top bar) makes a new folder where you are, as both a BOOX Notes
  folder and a Library bookshelf. **Notebook** inside a folder starts the new
  notebook in that folder (making the Notes folder first if it was only a
  bookshelf). **Hold › Move to…** moves a notebook or book to another folder, or
  out of all folders. **Hold a folder** to **Rename** it, **Move** it (with
  everything inside) into another folder, or **Delete** it. Each acts on both
  the BOOX Notes folder and the bookshelf. When deleting a folder with things in
  it, you choose between moving them up one level first or deleting them too
  (they go to the Trash).
- **Show on My files** (in the sort menu): **Recent** (the default) shows the
  folders plus as many recently used items as fit on the screen, with everything
  else that isn't in a folder in **Unsorted**. **Unfiled only** shows items not
  in any folder. **All items** shows everything, including items in folders.
- **Bottom strip:** battery and Wi-Fi. Tap either one to open its settings.
- **Home button:** from anywhere, returns to the top of My files.

## Known limits

- **Opening a notebook directly uses BOOX's documented "open note" request**
  (from BOOX's OnyxAndroidDemo sample), which dates from 2019. If your firmware
  makes a new blank notebook instead of opening the one you tapped, reBooxable
  notices the next time you come back, tells you which blank copy to delete, and
  from then on opens the Notes app instead.
- **Note thumbnails show your handwriting on a plain white page.** Page
  templates (lines, grids, planners) aren't drawn. The thumbnail is the page
  you last wrote on; book thumbnails always show the cover.
- **A BOOX firmware update could change how notes are stored.** If it does,
  notebook thumbnails might stop appearing until the app is updated. Books and
  everything else keep working.
- **Page numbers in list view:** PDFs always show their page count. For other
  books, the current page appears once the BOOX reader has saved one.

## Diagnostics

**Hold the ☰ button** for a second. reBooxable writes
`Download/reBooxable-diagnostics.txt`, which lists the folders and database
*field names* it can see, and which BOOX app screens are available. It records
value types and sizes, not your note titles or book text. If something doesn't
show up right, attach that file to a GitHub issue. If the app ever crashes, the
details are saved to `Download/reBooxable-crash.txt` and included in the
diagnostics.

## Release builds (for maintainers)

Every release must be signed with the same key, or people can't install it over
their current version. Make the key once and back it up somewhere safe.

1. In Android Studio choose **Build > Generate Signed App Bundle or APK > APK**,
   then **Create new…** to make a key store file (for example
   `rebooxable-release.jks`, kept *outside* the project folder) with a key alias such
   as `rebooxable`. Choose the **release** build variant to build a signed APK.
2. Optional, so `gradlew assembleRelease` signs automatically: create
   `keystore.properties` next to `settings.gradle.kts`:

   ```
   storeFile=C:/keys/rebooxable-release.jks
   storePassword=...
   keyAlias=rebooxable
   keyPassword=...
   ```

   `keystore.properties` and key files are listed in `.gitignore`, so they are
   never committed.
3. Before each release, raise `versionCode` (by 1) and `versionName` in
   `app/build.gradle.kts`, then attach the signed APK, renamed to
   `reBooxable-<version>.apk`, to a new GitHub release.

## License

MIT; see `LICENSE`. You can use, change and share reBooxable freely, as long as
the copyright notice ("Copyright (c) 2026 Intelligent Storage") and the license
text stay with it. Parts of the note-reading code are adapted from
obsidian-boox-cloud-sync (MIT); see `THIRD_PARTY_NOTICES.md`.

## Project layout

- `app/src/main/java/io/github/intelligent_storage/rebooxable/format/`: plain-Java readers for BOOX's note
  formats (database encoding, strokes, pen styles) and EPUB covers. Ported from
  obsidian-boox-cloud-sync, MIT license; see `THIRD_PARTY_NOTICES.md`.
- `app/src/main/java/io/github/intelligent_storage/rebooxable/data/`: reading notes, books and reading
  progress, drawing thumbnails, and opening apps.
- `app/src/main/java/io/github/intelligent_storage/rebooxable/ui/`: the screens (Jetpack Compose).
