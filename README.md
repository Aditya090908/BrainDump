# 🧠 BrainDump 2.1.1 candidate

### Your thoughts. Your memory. Your private AI.

**BrainDump** is an offline-first Android second brain designed to help you capture thoughts, organize ideas, remember important things, and interact with your personal knowledge using on-device AI.

Built with Kotlin, Jetpack Compose, Room Database, and Google's LiteRT-LM runtime, BrainDump combines a personal thought-management system with a locally running **Gemma 3 1B AI assistant**.

Your saved thoughts stay on your device, and AI inference runs locally without requiring a cloud AI API.

<p align="center">
  <img src="https://img.shields.io/badge/Candidate-2.1.1-8B5CF6?style=for-the-badge" alt="Candidate 2.1.1" />
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/AI-Gemma%203-4285F4?style=for-the-badge" alt="Gemma 3" />
  <img src="https://img.shields.io/badge/Architecture-Offline--First-64748B?style=for-the-badge" alt="Offline First" />
</p>

---

## ✨ What is BrainDump?

You shouldn't have to remember everything. Your second brain should.

BrainDump gives your thoughts a private home. Quickly save ideas, plans, tasks, and reminders. Find them later, organize them, or ask BrainDump AI to help you understand what you've written.

## 🚀 Features

### 📝 Thought Management
- Quickly capture and save thoughts.
- Store thoughts locally using Room Database.
- Browse your saved thoughts in the Library.
- Search and filter your collection.
- Mark important thoughts as favorites.
- Manage your personal collection.

### 🤖 BrainDump AI — Your Offline Assistant

Powered by **Gemma 3 1B IT INT4**, running directly on your Android device through Google's LiteRT-LM runtime.

BrainDump AI supports:

| Capability | Description |
|---|---|
| General chat | Ask questions and have text-based conversations. |
| Thought summaries | Summarize your saved thoughts. |
| Task extraction | Find actionable tasks in your notes. |
| Deadline detection | Identify dates, deadlines, and appointments in your thoughts. |
| Categorization | Group related thoughts into categories. |
| Thought retrieval | Ask questions about your saved thoughts using locally retrieved context. |
| Scoped context | Choose which saved thoughts the assistant can read. |

**Personal knowledge with transparent context**

BrainDump AI retrieves relevant saved thoughts from your local database and includes them in its prompts.

It also indicates how many thoughts were actually used, rather than pretending it has access to your entire library.

### 🔔 Smart Reminders
- Create reminders for important things.
- Schedule notifications using Android AlarmManager.
- Support exact alarm scheduling where permitted.
- Reminder notification channels.
- Reminder reconciliation after device boot.
- Permission and delivery-status handling.

### 🎨 Interface & Experience
- Modern Jetpack Compose interface.
- Material 3 components.
- Light and dark theme support.
- Frosted-glass surfaces and overlays.
- Smooth screen transitions and animations.
- Haptic feedback.
- Reduced-motion support.

### 🔒 Privacy & Offline-First Design
- Saved thoughts are stored locally. This candidate opts out of Android backup and device transfer. Keep a separate copy of important notes before changing devices.
- Gemma inference runs on-device.
- No cloud AI API is required for local inference.
- No internet connection is required for inference once the model is installed.
- The assistant only receives thoughts that the application explicitly retrieves and adds to its prompt.

---

## 🧠 How the Offline AI Works

BrainDump uses a local inference pipeline:

```text
             BrainDump App
                   |
                   v
            User's Question
                   |
                   v
           Thought Retrieval
                   |
                   v
             Room Database
                   |
                   v
            Bounded Context
                   |
                   v
            LiteRT-LM Runtime
                   |
                   v
             Gemma 3 1B IT
                   |
                   v
           BrainDump AI Answer
```

The model runs locally using the CPU backend configured in the application.

There is no cloud inference step in this pipeline.

### Model Information

| Specification | Details |
|---|---|
| Model | Gemma 3 1B IT |
| Quantization | INT4 |
| Runtime | LiteRT-LM |
| Runtime version | 0.16.1 |
| Backend | CPU |
| Model format | `.litertlm` |
| Model filename | `gemma3-1b-it-int4.litertlm` |
| Approximate model size | 557 MiB |

**Model limitations:** Gemma 3 1B IT is a compact text-generation model. It is not equivalent to a large cloud-based model and does not natively provide image understanding, audio transcription, or live internet search.

The model does not automatically access your database. The application retrieves and supplies relevant thoughts as context.

---

## 🛠️ Technology Stack

| Technology | Purpose |
|---|---|
| Kotlin | Primary application language |
| Jetpack Compose | Declarative Android UI |
| Material 3 | UI components and design system |
| Room 3 | Local database |
| Kotlin Coroutines | Asynchronous operations |
| Android AlarmManager | Reminder scheduling |
| LiteRT-LM | On-device AI inference |
| Gemma 3 1B IT | Local language model |
| KSP | Room code generation |
| JUnit | Unit testing |

---

## 📱 Android Requirements

| Setting | Value |
|---|---|
| Application ID | `com.example.braindump` |
| Candidate version | `2.1.1` |
| Version code | `4` |
| Minimum Android SDK | 26 (Android 8.0) |
| Compile SDK | 37 |
| Target SDK | 37 |
| Language | Kotlin |

Device compatibility and AI performance depend on available memory, hardware, and Android configuration.

---

## ⚙️ Installation

### Option 1 — Download the APK

**[Download BrainDump 2.1.0](https://github.com/Aditya090908/BrainDump/releases/tag/v2.1.0)**

> **Upgrading from a debug build?** The release uses a different signing key. Android requires a fresh install. Uninstalling deletes local app data, so save your notes elsewhere first.

1. Download the APK from GitHub Releases.
2. Install it on your Android device.
3. Open BrainDump.
4. Install Gemma for generated answers. In the 2.1.1 candidate you can also ask to set or list reminders when the model is unavailable. Confirm the proposed time before saving.

### Option 2 — Build from Source

Clone the repository:

```bash
git clone https://github.com/Aditya090908/BrainDump.git
```

Open the project in Android Studio and allow Gradle to synchronize.

Build the debug APK:

```bash
./gradlew assembleDebug
```

Run unit tests:

```bash
./gradlew testDebugUnitTest
```

Generated APK location:

```text
app/build/outputs/apk/debug/app-debug.apk
```

See the [engineering audit and release checklist](PRODUCTION_READINESS.md) for signing, testing and upgrade details.

### Installing the Gemma Model

BrainDump expects the model in its app-specific external files directory:

```text
Android/data/com.example.braindump/files/models/
```

Expected filename:

```text
gemma3-1b-it-int4.litertlm
```

BrainDump verifies the full model before loading it. The supported file is 584,417,280 bytes with SHA-256
`1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be`.
Other builds with the same filename will fail verification. On Windows, compare the digest with
`Get-FileHash .\gemma3-1b-it-int4.litertlm -Algorithm SHA256`. Keep the original file intact.
If verification fails, saved thoughts and reminder commands remain available.

Model provisioning is separate from the application APK. Once installed, inference does not require an internet connection.

---

## 🗺️ Development Roadmap

### Completed
- [x] Android application foundation
- [x] Thought capture and local persistence
- [x] Library and favorites
- [x] Search and filtering
- [x] Reminder scheduling and notifications
- [x] Light and dark themes
- [x] Glass UI components and animations
- [x] On-device Gemma integration
- [x] Local AI conversation interface
- [x] Thought summaries and task extraction
- [x] Deadline detection and categorization
- [x] Context-aware retrieval from saved thoughts
- [x] Model lifecycle and resource management
- [x] BrainDump 2.1.0 version update

### Future Improvements
- [ ] Persistent AI conversation history
- [ ] More advanced personal knowledge retrieval
- [ ] Improved task and reminder workflows
- [ ] Further device compatibility and performance testing
- [x] Signed APK distribution through GitHub Releases

---

## ⚠️ Current Limitations

BrainDump is an actively developed project.

- The local AI model may make mistakes on complex questions.
- AI answers can be incomplete or inaccurate; important dates and tasks should be checked.
- Thought retrieval currently uses bounded, keyword-based matching rather than a full semantic vector database.
- Only thoughts supplied in a prompt are available to the assistant.
- The current chat transcript is maintained in memory and is not a persistent chat-history database.
- Model initialization and inference require sufficient available device memory.
- Reminder delivery depends on Android permissions and device power-management behavior.

---

## 🔐 Privacy Philosophy

Your thoughts are personal.

BrainDump is designed to keep your notes and AI processing on your device rather than sending your private thoughts to an external AI service.

**A useful personal AI assistant without making your personal data the product.**

---

## 👨‍💻 Author

**Aditya Kumar**

- GitHub: [@Aditya090908](https://github.com/Aditya090908)
- Repository: [BrainDump](https://github.com/Aditya090908/BrainDump)

Built with Kotlin, Jetpack Compose, and a passion for private, offline-first AI.

---

<p align="center">
  <strong>BrainDump 2.1.0 — Think freely. Remember everything.</strong>
</p>
