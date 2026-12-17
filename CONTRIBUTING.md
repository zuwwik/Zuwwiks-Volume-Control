# Contributing

Use JDK 21, Android SDK 36 and the Gradle wrapper.

```sh
./gradlew :app:ktlintFormat
./gradlew :app:ktlintCheck :app:detekt :app:lint :app:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
```

Keep changes focused. Test gestures, the mixer and permission changes on a physical device when modifying system integration. Root-dependent tests require a compatible rooted ROM.

Keep signing keys and local files outside the repository. Preserve the package and component names when updating an existing installation.

The MagicNumber rule permits small numeric literals and excludes presentation geometry in the UI package and test fixtures. Root transport and archive error boundaries report exceptions explicitly. Material's vararg color setter requires an array copy.
