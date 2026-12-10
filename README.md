# Telephone & Address Directory

An offline Android contact directory styled after a pastel "Telephone & Address Directory" sheet.

- **Home**: only the nickname (or name and surname for someone without one) and main mobile, grouped A–Z by what
  is shown, with an alphabet bar on the right (tap or drag to jump).
- **Search**: name, surname, nickname, role, any of their numbers, e-mail, address or city. Numbers match however
  they are spaced.
- **Contact page**: photo with name and surname on one line under it and the nickname below that (":) Sam"),
  Call, Message and E-mail buttons, then one field to a line: Mobile (then Mobile 2, Mobile 3 … for someone with
  more numbers), Role, E-mail, Address and City. Tapping a number calls it; with more than one number, Call and
  Message ask which. Tapping the address or city opens it in a maps app.
- **Add / Edit / Delete**: name and mobile are required; every number and the e-mail are checked before saving.
  **Add another number** under Mobile adds a Mobile 2, Mobile 3 … row; each row can be removed, and removing the
  main number moves the next one up. Empty rows and a number typed twice are dropped on saving.
  Role is free text, right under the numbers on the form.
- **Photo**: picked with the system photo picker, cut square (512 × 512 px) and kept in the app's own storage.
  A contact without one shows the first letter of their name.
- **Settings** (gear at the top of Home): Import, Export, and About (version and build, install or update date,
  number of contacts saved).
- **Export**: every contact, in directory order, to a file the user names and places with the system "save as" picker.
  A contacts file (`.vcf`, vCard 3.0 with photos) opens in any phone's Contacts app, and Import reads it back as it was.
  A spreadsheet (`.csv`, UTF-8 for Excel, without photos) has the headings Name, Surname, Nickname, Role, Mobile,
  E-mail, Address, City, with Mobile 2, Mobile 3 … after Mobile when anyone has more than one number (one number
  to a cell); cells that start like a formula (`=`, `+`, `-`, `@`) get a leading apostrophe.
- **Import**: from a vCard (`.vcf`, as the phone's Contacts app exports it, photos included) or a CSV
  spreadsheet (Google Contacts, Outlook, or your own sheet with headings such as Name, Mobile, City).
  Every number a person has comes in, mobiles first (faxes and pagers are left out): every TEL line of a card, and
  in a sheet every Mobile / Phone column (Mobile 2, WhatsApp, Alternate number, Landline, Home Phone 2 …) and
  cells holding several numbers ("98765 43210 / 99887 76655", "…, …", Google's "… ::: …").
  Everyone found is listed before saving. Someone already saved under the same name who brings numbers the
  directory does not have starts ticked, and importing adds those numbers to the saved contact rather than making
  a second one. Others whose numbers are already in the directory, or listed twice, start unticked,
  and people without a name or a usable mobile number are shown but cannot be ticked.
  A `.vcf` opened in a file manager or shared from a chat offers **Add to directory**, which opens the same screen.

Contacts are stored only on the phone (Room database, photos in `files/photos`). No permissions are requested.

## Build

```sh
export JAVA_HOME="$HOME/.jdks/jdk-21.0.13.1+2"
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk (signed with the debug key)
./gradlew testDebugUnitTest      # unit tests + screenshots in app/build/screenshots
```

Kotlin, Jetpack Compose, Room, Navigation. Min SDK 26 (Android 8.0).
