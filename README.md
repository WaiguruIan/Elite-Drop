# Elite Drop 

Elite Drop is a high-speed local file sharing application for Android. It allows users to transfer photos, videos, audio, apps, and documents between devices (Phone to Phone or Phone to PC) instantly over a local network or hotspot, with no size limits. The receiver does not need to have the app installed—just any modern web browser.

## Key Features

- **Turbo Speed Transfers**: Optimized for high-speed local data streams using a custom 128KB buffer architecture.
- **Dynamic Sharing Gallery**: Add files to an ongoing transfer in real-time. Receivers are instantly notified in their browser to refresh and see new items.
- **Advanced Background Sharing**: Powered by an Android Foreground Service and Partial Wake Locks, ensuring sharing remains active and fast even when the screen is dark or the app is minimized.
- **Smart ZIP Estimation**: Automatically predicts compressed file sizes based on file types (Docs, Media, APKs) before the transfer starts.
- **Interactive Previews**: Preview photos, play videos, and listen to audio directly from the sender's dashboard or the receiver's web portal.
- **Cross-Platform Support**: Share to any device with a modern web browser (Windows, Mac, Linux, iOS, Android).
- **Secure Access**: Protect your transfers with a generated 4-digit PIN to ensure only intended recipients can access your files.

## Premium Experience

- **Seamless Onboarding**: A high-fidelity introduction page featuring a custom-drawn, split-arrow data stream animation with moving file icons.
- **Professional Dashboard**: Expandable device cards that show individual file progress and instant cancellation feedback.
- **Theming**: Full support for both Light and Dark modes, adapting perfectly to system settings.

## Technical Implementation

- **Language**: Kotlin
- **UI Framework**: Jetpack Compose (Modern, declarative UI)
- **Networking**: Ktor (Embedded high-performance HTTP server)
- **Image Loading**: Coil (Custom fetchers for APK icons and media thumbnails)
- **Concurrency**: Kotlin Coroutines & Flow
- **Architecture**: MVVM with Foreground Service integration

## Getting Started
1. On your Android device, go to the **[Releases](https://github.com/WaiguruIan/Elite-Drop/releases)** section.
2. Download the latest version of the `EliteDrop.apk` file.
3. Open the downloaded file and tap **Install** (you may need to grant permission to "Install from unknown sources" in your settings).
4. Launch **Elite Drop** and you're ready to go!
