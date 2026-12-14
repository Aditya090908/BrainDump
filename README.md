# BrainDump

**Target release — BrainDump 2.0 / Phase 3.7**

The Android application module targets version name `2.0` and version code `2` under the existing application ID `com.example.braindump`.

<p align="center"><strong>A private space to capture thoughts, organize ideas, and remember what matters.</strong></p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Storage-Local--first-64748B?style=flat-square" alt="Local-first storage" />
</p>

BrainDump is an Android thought-management app built around a simple idea: capture a thought quickly, then organize it when you're ready. Save ideas locally, find them later, mark important thoughts as favorites, and create reminders.

> **Project status:** Work in progress. AI-powered organization and other roadmap items are future plans, not currently shipped functionality.

## Screenshots

<p align="center">
  <img src="screenshots/home%20page.jpeg" alt="BrainDump home screen" width="32%" />
  <img src="screenshots/all-thoughts.jpeg" alt="All saved thoughts" width="32%" />
  <img src="screenshots/favorites.jpeg" alt="Favorite thoughts" width="32%" />
</p>

## Current Features

- Quick thought capture
- Local persistence for saved thoughts
- Search and filtering
- Favorites for important thoughts
- Reminders and notifications
- Native Android UI using Jetpack Compose
- Light and dark appearances

## Technology

| Technology | Role |
|---|---|
| Kotlin | Main application language |
| Jetpack Compose | Android UI |
| Room | Local database |
| Android SDK | Platform APIs |
| Kotlin Coroutines | Asynchronous work |
| AlarmManager | Reminder scheduling |
| Material 3 | UI components |

## Project Direction

The longer-term goal is to make BrainDump a thoughtful, privacy-conscious personal idea assistant. Planned ideas include AI-assisted summaries and categories, semantic search, natural-language reminder creation, and privacy-aware offline capabilities. These are exploratory roadmap items, not currently available features.

## Getting Started

1. Clone the repository:
   ```bash
   git clone https://github.com/Aditya090908/BrainDump.git
   ```
2. Open the cloned `BrainDump` folder in Android Studio.
3. Allow Gradle to sync and download dependencies.
4. Select an Android emulator or connect a device with USB debugging enabled.
5. Run the app configuration.

## Roadmap

- [x] Android application foundation
- [x] Thought capture and local persistence
- [x] Search and favorites
- [x] Reminder and notification flow
- [x] Light and dark appearance
- [ ] Verify and document all feature behavior
- [ ] Add a reproducible release build
- [ ] Publish an installable APK or GitHub release
- [ ] Explore privacy-first AI features

## Author

**Aditya Kumar** · [@Aditya090908](https://github.com/Aditya090908)
