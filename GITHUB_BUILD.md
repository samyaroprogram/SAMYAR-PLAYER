# Build SAMYAR PLAYER with GitHub Actions

This project includes a GitHub Actions workflow that builds:
- Android debug APK on Ubuntu
- Windows MSI and EXE installers on Windows

## Upload the project to GitHub

1. Create a new repository on GitHub.
2. Extract this ZIP on your computer.
3. Open the extracted `SAMYAR-PLAYER` folder.
4. Upload the contents of that folder to the repository. The hidden `.github` folder must also be included.
5. Commit the files to the `main` branch.

## Start the build

1. Open the repository on GitHub.
2. Select the **Actions** tab.
3. Choose **Build SAMYAR PLAYER**.
4. Click **Run workflow** and select `main`.
5. Wait for both jobs to finish successfully.

## Download the results

Open the completed workflow run. At the bottom, under **Artifacts**, download:
- `SAMYAR-PLAYER-Android-APK`
- `SAMYAR-PLAYER-Windows`

GitHub Actions performs compilation on its hosted machines. This local environment cannot download Gradle distributions because outbound DNS/network access is unavailable.

## Important project status

A successful build only confirms that this current project compiles and packages. The included README identifies this as a Phase 1 UI foundation. Real local music scanning, audio playback, database persistence, equalizer, lyrics, and Wi-Fi synchronization are not implemented yet.
