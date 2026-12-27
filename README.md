# Daily Learning

A small daily app for keeping the mind active: one short lesson, one or more challenges, and questions that bring earlier lessons back. Large text, big buttons, no accounts. Progress stays on the person's own phone and is never sent anywhere.

- `index.html` is the whole app. It runs in any browser.
- `android/` is the Android app that shows it. It works offline and updates its page from this repository.

## Changing the app
1. Edit `index.html`. Lessons are in `COURSES` and word puzzles in `WORDS`. The first answer listed is the right one. Never reuse or rename a lesson `id`, because saved progress refers to it.
2. Raise the number in `<meta name="app-version" content="...">`. Phones ignore a page whose number has not gone up.
3. Run `python3 android/sync.py`, which writes the phone's copy.
4. Test it, then push to `main`.

Phones look for a newer page when the app is opened, at most once an hour, and show it the next time the app is opened. If a new page fails to start, the phone goes back to the last one that worked.

**A push to `main` reaches every phone, so test first.**

## Building the Android app
Only needed when something under `android/` other than the page changes. Raise `versionCode` in `android/app/build.gradle`, then run `gradle assembleRelease` inside `android/`. Signing needs `release.jks` and `keystore.properties`, which are private and are not in this repository.

The font is Atkinson Hyperlegible, under the SIL Open Font License.
