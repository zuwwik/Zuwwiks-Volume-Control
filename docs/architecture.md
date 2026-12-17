# Architecture

System entry points retain their component names so updates preserve Android service permissions and the application identity.

- `gesture` owns pointer tracking and converts movement in dp to volume changes.
- `audio` contains the Android audio adapter, root command transport and playback state. The application owns the pending ringer-mode operation.
- `settings` contains the preference models, archive validation and asynchronous transfer.
- `ui` contains the settings screen components, mixer, indicators and overlay window operations. UI queries are cancelled when their views detach.

The foreground service owns the gesture windows. The accessibility service supplies a trusted overlay host and observes window changes when app exclusions are configured.

Preferences are stored in one SharedPreferences file. Android and AppCompat handle application locales. Root control requests use a serialized session with bounded replies and deadlines. Privileged operations run only through the explicit root command entry point.

## Compatibility

Basic gestures use public Android APIs. Root capabilities depend on the ROM's private audio interfaces and are checked when enabled or imported. Android does not expose a public readback of arbitrary per-player gain; the app remembers applied values for live player IDs and uses the reported mute state where available.

App exclusions use window-state accessibility events without requesting access to window contents. The current foreground package becomes known when a qualifying activity event arrives.

The system limits opacity of untrusted touch-through overlays on Android 12 and later. The accessibility overlay permission permits opaque indicators.
