# Build notes

This is a starter project, not a verified release build.

1. Install JDK 17.
2. Install Android Studio and Android SDK Platform 36.
3. Open the project root.
4. Allow Gradle sync.
5. Resolve any toolchain compatibility warnings using official Kotlin, Compose Multiplatform, AGP, and Gradle documentation.
6. Run Android:
   `gradle :composeApp:assembleDebug`
7. Run Windows desktop:
   `gradle :composeApp:run`
8. Package Windows:
   `gradle :composeApp:packageMsi`

For Windows command prompt, use `gradle.bat` or `gradlew.bat` if a wrapper has been generated.

The project has not been compiled in this file-generation environment. Confirm a successful build before treating it as a working release.
