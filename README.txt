Use this project with the bundled v28 APK; the original Android Studio project is unnecessary.
base/main.dex and base/bridge.dex retain the v28 behavior and add a Phone notifications entry next to the existing donation control in Settings.
The build reconstructs resource definitions from v28, builds the FCM client and checks the original resource IDs before exporting an unsigned APK.
No private signing key or Firebase service-account credentials are included.
On a private GitHub repository, put the extracted contents at repository root (including .github/workflows/build.yml), then use Actions > Build 72Virgin notification update > Run workflow.
Return the aligned unsigned APK for signing with the v28 update key. Do not install an unsigned file.
Deploy server/index.patch and the companion PHP files from server/ and configure the same Firebase project's authorized sender and scheduled worker. Setup details are in server/SETUP.txt. The phone receiver suppresses alerts when it cannot verify the signed-in account online. Runtime and end-to-end device testing are pending.
