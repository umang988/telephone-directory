# Telephone & Address Directory

An offline contact book for Android, styled after a pastel paper "Telephone & Address Directory".
Your contacts stay on your phone: no account, and nothing is sent anywhere.

**Version 1.4** · Android 8.0 or later · [Download the APK](https://github.com/umang988/telephone-directory/releases/latest)

| Home | Contact | Add / Edit |
|:---:|:---:|:---:|
| <img src="docs/screenshots/home.png" width="260" alt="Home: contacts grouped A to Z with their main mobile and an alphabet bar on the right"> | <img src="docs/screenshots/contact.png" width="260" alt="Contact page: photo, name, nickname, Call, Message and E-mail buttons, then three mobile numbers, role, e-mail, address and city"> | <img src="docs/screenshots/edit.png" width="260" alt="Edit form with messages under a missing name, a short mobile number and an incomplete e-mail"> |

| Search | Import | Settings |
|:---:|:---:|:---:|
| <img src="docs/screenshots/search.png" width="260" alt="Searching for 'ah' finds Bhavesh Shah and Samantha Smith"> | <img src="docs/screenshots/import.png" width="260" alt="Import review: seven people found in a .vcf file, five ticked, with notes such as 'Adds 97271 12345 to the saved contact' and 'Already in your directory'"> | <img src="docs/screenshots/settings.png" width="260" alt="Settings: import, export as contacts file or spreadsheet, and About with version, update date and number of contacts"> |

## Features

### Directory
- **Home** lists everyone by name and surname with their main mobile, grouped A–Z. Tap or drag the alphabet bar
  on the right to jump to a letter.
- **Search** looks in name, surname, nickname, role, every number, e-mail, address and city. Numbers match
  however they are spaced, so `9876543210` finds `+91 98765 43210`.

### Contact page
- Photo, then name and surname, and the nickname below them (":) Sam").
- **Call**, **Message** and **E-mail** buttons. Someone with more than one number is asked which one to use.
- One field to a line: Mobile (then Mobile 2, Mobile 3 …), Role, E-mail, Address and City. Tap a number to
  call it, or the address or city to open it in a maps app.

### Adding and editing
- Name and mobile are required. Every number (7 to 15 digits) and the e-mail are checked before saving.
- **Add another number** adds Mobile 2, Mobile 3 … rows. Each row can be removed, and removing the main number
  moves the next one up. Empty rows and a number typed twice are dropped on saving.
- **Photo**: tap the round picture at the top of the form to pick one from the system photo picker. It is cut
  square (512 × 512 px) and kept in the app's own storage. **Remove photo** sits beside it once one is set.
  A contact without a photo shows the first letter of their name.

### Import
From a contacts file (`.vcf`, as your phone's Contacts app exports it, photos included) or a CSV spreadsheet
(Google Contacts, Outlook, or your own sheet with headings such as Name, Mobile, City).

- Every number a person has comes in, mobiles first. Faxes and pagers are left out. That covers every phone
  line of a card, and in a sheet every Mobile or Phone column (Mobile 2, WhatsApp, Alternate number, Landline,
  Home Phone 2 …) and cells holding several numbers (`98765 43210 / 99887 76655`, Google's `… ::: …`).
- Everyone found is listed before anything is saved, and you choose who comes in:
  - Someone already saved under the same name who brings new numbers starts ticked, and their numbers are
    added to the saved contact instead of making a second one.
  - People whose numbers are already in the directory, or listed twice in the file, start unticked.
  - People without a name or a usable mobile number are shown but cannot be ticked.
- A `.vcf` opened in a file manager or shared from a chat offers **Add to directory**, which opens the same
  screen.

### Export
Every contact, in directory order, to a file you name and place with the system "Save as" picker.

| Format | Opens in | Contents |
|---|---|---|
| Contacts file (`.vcf`, vCard 3.0) | Any phone's Contacts app, and this app's Import | Everything, photos included |
| Spreadsheet (`.csv`, UTF-8) | Excel, Google Sheets | Name, Surname, Nickname, Role, Mobile (Mobile 2, Mobile 3 … when anyone has more), E-mail, Address, City. No photos. |

In the spreadsheet, cells that start like a formula (`=`, `+`, `-`, `@`) get a leading apostrophe so Excel
shows them as text.

### Settings
The gear at the top of Home opens Import, both exports, App updates, and About: version and build, install or
update date, and how many contacts are saved.

### Updates
Settings → App updates looks for the newest [release](https://github.com/umang988/telephone-directory/releases)
on GitHub each time Settings opens. When there is a newer version it shows **Update now** and what's new. A tap
downloads the APK and opens Android's installer, which asks before updating. The first time, Android asks to
allow installs from this app. Contacts and photos are kept.

## Privacy

Contacts live only on the phone, in a Room database with photos in the app's `files/photos` folder.
Nothing about your contacts leaves the phone. The app goes online only for App updates: it reads the latest
release on GitHub and downloads its APK. That needs the internet permission, and installing the update needs
Android's "Install unknown apps" permission for this app, which Android asks for the first time.
Calls, messages, e-mail and maps are handed to the apps you already use.

## Building

You need JDK 17 or later and the Android SDK (compile SDK 36).

```sh
export JAVA_HOME=/path/to/jdk-21
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest      # unit tests, plus screenshots in app/build/screenshots
```

The release APK is signed with the debug key so it can be sideloaded straight away. Swap in a real signing
config before publishing it to a store. Android only updates an app with an APK signed by the same key, so
releases must be built on the computer whose debug key signed the copies already installed.

The screenshots above come from `ScreenshotTest`, which draws each screen with Robolectric, so no device or
emulator is needed. `docs/screenshots` holds copies cut to phone height.

## Versions

Every release raises `versionCode` and `versionName` in [`app/build.gradle.kts`](app/build.gradle.kts) and is
tagged `v<versionName>` (for example `v1.2`). A new feature raises the minor number (1.2 → 1.3), and a release
with only fixes raises the patch number (1.3 → 1.3.1). The installed version is shown in Settings → About.

To publish a version so that phones can update to it from Settings:

```sh
./gradlew assembleRelease
git commit -am "Telephone & Address Directory 1.4 (build 5)"   # the message body becomes the release notes
git tag -a v1.4 -m "Telephone & Address Directory 1.4 (build 5)"
git push --follow-tags
powershell -ExecutionPolicy Bypass -File scripts/publish-release.ps1
```

[`scripts/publish-release.ps1`](scripts/publish-release.ps1) creates the GitHub release for the tag and attaches
the APK as `telephone-directory-<version>.apk`. The app compares the tag with its own `versionName`.

## Built with

Kotlin 2.2, Jetpack Compose (Material 3), Room, Navigation Compose and coroutines.
Min SDK 26 (Android 8.0), target SDK 36.
