# Veasna Lite for Android

Private messages that go straight from your phone to your contacts. No phone number, no email,
no server that keeps your messages. Veasna Lite speaks the open Veasna protocol
([veasna-core](https://github.com/veasna-im/veasna-core)), so it talks to Veasna Lite on Windows,
macOS and Linux ([veasna-desktop](https://github.com/veasna-im/veasna-desktop)).

- Add contacts by QR code, a link, or an 8-digit code read out in person or on a call
- Chat with Jassica, a test contact that answers what you send
- Messages, replies, reactions, edits, deletes, read ticks, forwarding, files and pictures
- Use one account on several devices (link a new one with a code and a 4-picture check)
- Profiles, honour badges, reputation and endorsements, `@@names`
- Search, block and unblock, notifications that hide the text unless you allow it
- Stays reachable in the background without any push service (can be turned off)

The app is a thin Kotlin + Jetpack Compose layer. Everything else (crypto, the protocol, the
network) is the Rust engine from veasna-core's `veasna-ffi` crate, called through UniFFI.

## Build

Needs JDK 21, the Android SDK (platform 37.1) and NDK, Rust with the Android targets, and
[cargo-ndk](https://github.com/bbqsrc/cargo-ndk).

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk
./scripts/build-core.sh          # the engine, at the veasna-core commit in core.rev
./gradlew assembleDebug
```

A build needs no relay setup: the engine has the current signed relay list built in, fetches newer
ones by itself, and uses the public iroh relays when none of those relays can be reached. To name
more places to fetch the list from, set `VEASNA_RELAY_LIST_URLS` (comma-separated
https URLs) or `veasna.relayListUrls` in `local.properties`.

`VEASNA_BUILD_DIR` moves all build output (engine and app) elsewhere, for example to a larger disk.

## Licence

MIT. The names "Veasna" and "Veasna Lite" and the logo are not covered by the licence: see
[TRADEMARKS.md](TRADEMARKS.md).
