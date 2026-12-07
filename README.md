# SpinFocus

A study display for Android: a **spinning vinyl record while your YouTube Music plays** and a **Pomodoro timer**, all on a single landscape screen designed to sit on your desk like a tabletop clock.

It is a personal project, built for a Huawei P Smart (FIG-LX3, Android 9).

## What it does

* **Animated vinyl:** the record spins while YouTube Music is playing. When paused, it gradually slows down and the tonearm lifts. The song's cover art acts as the center label, and the background adapts to its color.
* **Music controls:** previous, play/pause, and next, plus a progress bar for the track.
* **Pomodoro:** focus, short break, and long break, with dots showing how many focus sessions you've completed toward the long break.
* **Alerts:** when each phase ends, a notification with vibration goes off, even if you're in another app.
* **Customizable:** duration of each phase, vinyl color (black, red, yellow, blue, or matching the cover art), and keep screen on.
* **Standby mode:** locked to landscape and full screen.

## How it works with YouTube Music

SpinFocus doesn't use your YouTube account or any Google API. It reads what the YouTube Music app is playing through Android media sessions (title, artist, cover art, and playback state) and sends playback controls to it. Because of that, it only needs a single permission: **notification access**, which you enable once in your phone's settings.

## Requirements

* Android 9 (API 28) or higher.
* The YouTube Music app installed.
* To build it: [Android Studio](https://developer.android.com/studio).

## How to install

1. Clone the repository and open it in Android Studio.
2. Wait for the Gradle sync to finish.
3. On your phone, enable Developer options and **USB debugging** (Settings > System > About phone, tap "Build number" 7 times).
4. Connect your phone via cable, select it at the top in Android Studio, and click **Run**.

## First use

1. Open SpinFocus and tap the prompt asking for notification access. Enable **SpinFocus** in the list.
2. Go back to the app, open YouTube Music, and play a song.
3. On Huawei phones, go to Settings inside the app > "App launch (Huawei)" and set SpinFocus to **Manage manually** with all three toggles enabled. Otherwise, EMUI may kill the app in the background.

## Project structure

All code lives in `app/src/main/java/com/vinilo/app/`:

| File | What it does |
| --- | --- |
| `MainActivity.kt` | Main screen, orientation, and full-screen mode |
| `Ui.kt` | UI: vinyl, tonearm, Pomodoro, controls, and settings |
| `MediaRepo.kt` | Reads YouTube Music playback info and sends controls |
| `Pomodoro.kt` | Timer logic, saved settings, and end-of-phase alert |

The UI is built with Kotlin and Jetpack Compose. Button icons and the vinyl record are drawn directly on a `Canvas`, with no extra libraries.

## Limitations

* The Pomodoro timer isn't saved if Android completely kills the app. The alert still triggers, but when you come back the timer starts from scratch.
* It only works with the YouTube Music app. If it doesn't find it, it falls back to the first music app currently playing.
* Tested on only one phone model.

## Disclaimer

SpinFocus is an independent project. It is not affiliated with, sponsored by, or endorsed by YouTube or Google. YouTube Music is a trademark of Google LLC.
