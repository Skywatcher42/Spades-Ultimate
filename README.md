# Spades Ultimate

An offline Android Spades card game built with Kotlin and Jetpack Compose.

## Current gameplay

- Four-seat table: human player and three computer-controlled opponents.
- Two game modes:
  - **Partnership:** South + North versus West + East.
  - **Individual:** each of the four players keeps an independent score.
- Standard 52-card deck, 13 cards per player, bidding, trick-taking and spades trump rules.
- Nil and Blind Nil bidding.
- Follow-suit enforcement and spades-breaking rules.
- AI bidding and card selection.
- Partnership and individual scoring, overtricks, bags and 10-bag penalties.
- First-to-500 match completion.
- Selectable player avatar, rules guide, sound effects and original synthesized background music (both configurable).
- Local device storage for scores and career statistics.
- Designed to run offline after installation.

## Build an installable APK

The repository includes a GitHub Actions workflow. Every push to `main` and manual workflow dispatch builds a debug APK.

1. Open the **Actions** tab.
2. Select **Android APK Build**.
3. Open the latest successful run.
4. Download the `Spades-Ultimate-debug-apk` artifact.
5. Extract the ZIP and install `app-debug.apk` on an Android device.

You can also build locally with JDK 17 and Gradle 8.9:

```bash
gradle --no-daemon assembleDebug
```

The APK output is `app/build/outputs/apk/debug/app-debug.apk`.

## Technology

- Kotlin 2.0.21
- Android Gradle Plugin 8.7.3
- Jetpack Compose / Material 3
- Minimum Android API 23
- Compile / target SDK 35

## Project status

This is an offline single-device game. It does not include online multiplayer, cloud accounts, advertising, or in-app purchases. AI opponents and local score tracking work without a network connection.
