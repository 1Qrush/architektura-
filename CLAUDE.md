# Arkitekturo

## After every UI change

Run the UI tests on the emulator, and the unit tests, before saying a change is done:

```sh
ANDROID_SERIAL=emulator-5554 ./gradlew testDebugUnitTest connectedDebugAndroidTest
```

- `ANDROID_SERIAL` is mandatory: without it the tests also run on any phone plugged in. Check the emulator's name
  with `adb devices`; never run them on a physical device.
- A failure is a bug to fix, not a test to loosen. `SearchStaysTest` guards a scroll bug that came back three
  times; see TESTING.md.
- When a UI bug comes back or a new one is fixed, add a test for it in `app/src/androidTest` and a line in
  TESTING.md.
