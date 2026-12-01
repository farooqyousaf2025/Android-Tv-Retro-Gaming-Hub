# CouchRetro — Android TV Retro Gaming Hub

CouchRetro is an Android TV-focused frontend for organizing a user's legally obtained retro game library and launching compatible installed emulators.

## Technology baseline
- Kotlin and Jetpack Compose for TV
- Android TV launcher support
- Room database for game and folder library data
- Storage Access Framework folder selection and ROM scanning
- Console detection and ROM filename parsing
- Emulator launch integration targeting RetroArch, DuckStation, PPSSPP, and Dolphin

## Requirements
- Android Studio with Android SDK Platform 35
- JDK 17
- Android TV device or emulator, API 26 or newer

## Build
Open this project in Android Studio, allow Gradle sync, then run the `app` configuration. From a terminal with the Android SDK configured, run `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).

## ROMs and BIOS files
This repository is intended for application source code only. It does not distribute commercial game ROMs, BIOS files, firmware, or copyrighted artwork. Add only files you have the legal right to use through the app's folder picker.

## Status
Active development baseline. Build verification, Android TV remote-navigation QA, emulator compatibility testing, and release signing are required before production release.