# Android SDK setup for SAMYAR PLAYER (Windows)

The project currently targets Android SDK Platform 36, Build Tools 36.0.0, and JDK 17 or newer. The existing Windows desktop build does not require the Android SDK.

## Official downloads

- Android command-line tools for Windows: https://dl.google.com/android/repository/commandlinetools-win-15859902_latest.zip
- Android SDK Platform-Tools for Windows (ADB): https://dl.google.com/android/repository/platform-tools-latest-windows.zip
- Android Studio (includes SDK Manager): https://developer.android.com/studio
- SDK Manager instructions: https://developer.android.com/tools/sdkmanager

Google publishes SDK Platform and Build Tools as SDK Manager packages rather than stable standalone installer links. Install these exact package IDs using SDK Manager:

- `platforms;android-36`
- `build-tools;36.0.0`
- `platform-tools`

An emulator is optional because a physical Android 12+ phone can be used for installation and testing.

## Manual command-line tools layout

1. Download the command-line tools ZIP above.
2. Create `C:\Android\cmdline-tools\latest`.
3. Extract the ZIP, then move the contents of its inner `cmdline-tools` folder (`bin`, `lib`, `NOTICE.txt`, `source.properties`) into `C:\Android\cmdline-tools\latest`. The final executable must be `C:\Android\cmdline-tools\latest\bin\sdkmanager.bat`.
4. Open PowerShell and run:

```powershell
$env:ANDROID_HOME = 'C:\Android'
$env:ANDROID_SDK_ROOT = 'C:\Android'
& 'C:\Android\cmdline-tools\latest\bin\sdkmanager.bat' --sdk_root='C:\Android' --install 'platforms;android-36' 'build-tools;36.0.0' 'platform-tools'
```

5. Accept the Android SDK license prompts when shown. Then verify:

```powershell
& 'C:\Android\cmdline-tools\latest\bin\sdkmanager.bat' --sdk_root='C:\Android' --list_installed
```

6. Build the APK from the project folder:

```powershell
$env:ANDROID_HOME = 'C:\Android'
$env:ANDROID_SDK_ROOT = 'C:\Android'
.\gradlew.bat --no-daemon :composeApp:assembleDebug
```

Expected APK path: `composeApp\build\outputs\apk\debug\composeApp-debug.apk`.

## If Google's package manifest is unreachable

Use Android Studio > More Actions > SDK Manager, set Android SDK Location to `C:\Android`, and install the three package IDs above from the SDK Platforms and SDK Tools tabs. If the SDK Manager cannot reach its repository, keep the downloaded ZIPs and retry on a network that can access Google's Android repository. Do not download SDK archives from untrusted mirror sites.

## Current machine status

The command-line tools were previously extracted under `C:\Android\cmdline-tools\latest`, but the SDK Platform 36, Build Tools 36.0.0 and Platform-Tools installation has not yet been verified. A prior SDK Manager attempt failed while downloading repository manifests, so no Android APK is claimed as built.
