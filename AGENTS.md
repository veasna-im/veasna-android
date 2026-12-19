# Instructions for AI coding agents

Read veasna-core's AGENTS.md as well: its rules apply here too. They cover the protocol as source
of truth, clean-room code, test vectors, crypto, no secrets, and compatibility.

## Specific to the Android app

1. **The app has no protocol logic.** No crypto, no envelope building, no networking of its own.
   Call a method of `im.veasna.core.Messenger` (veasna-core `crates/veasna-ffi`). If one is
   missing, add it to the engine first, then move `core.rev` to that commit.
2. **Never show or log secrets.** The 24 words appear only on the backup screen, behind a warning,
   with screenshots blocked. The database key lives only wrapped by the Android Keystore.
3. **Accessibility is required.** Every control has a label (contentDescription or text), targets
   are at least 48 dp, text meets WCAG 2.2 AA contrast, and screens work with TalkBack and at 200 %
   font size.
4. **Plain-language copy.** Short sentences that say what happened and what to do. No jargon such
   as "envelope", "relay mailbox" or "SAS" in the app.
5. **No Google services.** No Firebase, no Play Services, no analytics. The app must build and run
   from source alone.

## Commands

```bash
./scripts/build-core.sh && ./gradlew assembleDebug lint
./scripts/leak-check.sh
```

## Pull requests

Include screenshots of every UI change, in light and dark mode. Say which parts an AI wrote or
helped with. Add a line under Unreleased in CHANGELOG.md; don't bump versions.

## Coding guidelines

Read `CODING-GUIDELINES.md` before you write code. It holds the rules shared by every Nokor IM and
Veasna Messenger repository: where code goes, errors, sync loops, compatibility, style by
language and pull requests. Run its checklist before you open a pull request.
