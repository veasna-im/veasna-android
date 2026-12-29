# Changelog

Plain-language notes for people who use or build Veasna Lite for Android. Newest first.

## Unreleased

### New

- **Polls.** 📎 now also makes a poll with 2 to 10 answers, in a chat or a group, for one answer or several. Everyone there sees who voted for what, and you can change your vote or take it back until the poll is closed. Only the person who made it can close it, and then everyone sees the same result. Older apps show the poll as text. You can make one once the other person's app, or in a group someone else's, can show polls.
- **All your older messages.** Scroll up and older messages load by themselves, back to the start of the chat. What you're reading stays in its place, and *Newest messages* takes you back down.
- **Go to any quoted message.** A tap goes there, however old the message is, and you can read on from there in both directions.
- **Search finds messages in groups too**, with the group and who wrote it. A tap on a message opens the chat right there, and you can read on from it in both directions.
- **Pinned messages.** Pin a message from its menu, and it stands above the chat, one tap away. Your pins are on all your devices, also the ones made in the desktop app. Nobody else sees them.
- **Formatted text in messages.** Bold, italic, strike, spoilers and code now look like they do in the desktop app, and links can be tapped. Headings and lists are new: start a line with `# `, `## ` or `### ` for a heading, with `- ` or `* ` for a bullet, or with a number like `1. `. Two spaces before a list line move it in. What you send and copy stays exactly what you typed.
- **Hidden text.** A spoiler stays covered until you tap it, and a second tap covers it again. TalkBack says that text is hidden and doesn't read it out before you show it.
- **Older group messages on a new device.** A device you link gets your groups with their older messages by itself. For one set up from your 24 words, Veasna Lite asks once on a device you already use: *Yes, give them*, *Not now* or *This isn't mine*. You can also do it later under *Devices*, which now shows which devices get them. Contacts, 1:1 chats and new group messages come to such a device without the question. Both devices need this version.
- **Look through your devices.** If your account is already on several devices, the app shows them once after this update, so you can see whether you know them all.
- **One question before you first write in a group from a new device of yours.** When a group, or a change to one, came only from a device this phone doesn't know, you can read it at once. Before the first thing you send, or when you open a group that such a device changed, the app asks *Is … your device?* What you typed, attached or picked stays, and goes out after a yes. After a no you can leave such a group on this phone only.

### Improved

- **Read when you've seen it.** A chat counts as read when its newest message is on your screen, not while you're looking at older ones.
- **A file that couldn't be sent takes no space.** What the app had already prepared of it is removed.
- **Read once is enough.** When you have read a group to its end on another device, its notification goes away here too.
- **Tidier chat list and quotes.** They show the words of a message without its marks, and *Hidden text* instead of a spoiler.
- **A new card for links.** The page's picture runs over the whole width, and a tap anywhere on the page opens it. The site's name and ✕ are below. Nothing is loaded before you tap *Show preview*, as before.
- **Captions show.** The text sent with a single photo or file is now shown under it.
- **What you type stays.** Text you haven't sent is still there when you come back to a chat, also after the app was closed. It stays on this device, encrypted with your messages.
- **No more jumping while you read.** A new message no longer pulls you away from older ones. The chat still follows new messages when you're at the end, and shows what you send.

## 0.0.42 — 2026-12-29

**Security update: please install it on all your devices.** This version has security fixes. We'll publish the details once the update is available for every app.

### Improved

- **A new device gets your whole chat history.** Messages written on a phone you lost and removed, or on a contact's removed device, no longer go missing on a device you link later. The same goes for messages more than a year old (veasna-core #107).
- **Your devices stay accepted after their first year.** A device's security certificate lasts a year. The app now renews it by itself, also when the device was off for long (veasna-core #105).
- **Releases are signed in a separate step** that a maintainer approves. The app and its signing key stay the same.
- **No emoji in your own name.** If the name you type has emoji, the app says so and keeps what you typed. Letters of every language, digits, ™ and © are fine. A name that already has emoji stays until you change it, and your contacts' names are shown as they are.

### Contributors

- @inmean

## 0.0.36 — 2026-12-25

### New

- **Remove a lost device.** Settings → Devices lists your devices; Remove stops your contacts, groups and other devices from writing to it. Veasna Lite closes on it when it is next online, says why, and offers to erase the account there. If someone may have used it unlocked, make a new account instead: a linked device holds your account's main secret (veasna-core #98).

### Improved

- **Less clutter in your relay mailbox.** Your devices no longer leave a new copy of the same security record there every 6 hours (veasna-core #103).

### Fixed

- **Messages to people who are offline are no longer lost.** In earlier versions, a message waiting for someone offline could be deleted before it was sent, without a warning. Everyone should update. Messages lost before the update don't come back, so send them again if they matter (veasna-core #100).
- **A message that is still waiting no longer shows as read** (veasna-core #101).

## 0.0.30 — 2026-12-23

### Improved

- **Pairing with a code connects you both at once.** Nobody has to approve afterwards. If a contact is stuck on "waiting", pair again with a new code (veasna-core #92).
- **You stay connected when your relays are down.** After about a minute without a working relay, the app switches to the public iroh relays, and goes back once one of yours works again. Messages stay end-to-end encrypted. While you are on a public relay, its operator can see which devices connect and when. Public relays don't hold messages for people who are offline, and pairing codes don't work there (veasna-core #90).
- **Builds from source connect right away**, with no relay setup, and can link a device (veasna-core #90).

### Contributors

- @inmean

## 0.0.25 — 2026-12-21

- Early Bird badge now shows for the people who have it: the app uses veasna-core with badge bit 5 (veasna-core #88). An Early Bird badge alone does not let someone endorse others.
- Mute a chat: the bell at the top of a chat silences its notifications for 1 hour, 8 hours, 2 days or until you turn them back on; tap it again to Unmute (it says until when). A muted chat shows 🔕 in the list with a grey unread count, and raises no notification. Your other devices (Veasna Lite and Nokor IM) follow.
- Groups show each person's picture (or first letter) beside their messages, once per run of messages, and their name in their own colour with an owner or admin label. Tap the name or the picture to see their profile (nokor-im/nokor #406).
- Recording a voice message is easy to see: the red dot blinks and sound bars scroll in as you speak, next to the time. In the player you can drag along the waveform to move through a voice message.
- Link previews: a message with a web link shows a card with a Preview button. Nothing loads until you press it, so your contact can't tell whether you opened the link. Then the card shows the site, the title, a short description and the page's picture. A YouTube video gets its thumbnail with a play button, and tapping it opens the video. ✕ hides the card (veasna-core #87).
- Group admins: a group's Admins section shows its owner and admins. Each group has one owner (the earliest admin unless the owner hands it on): only the owner removes admins or makes someone else owner; admins rename, add and remove people, make admins and step down, each asked first. A group with no admin can be taken over by any member. When the owner has been away for 30 days, the members' apps agree by themselves to make the next admin (or the earliest member) owner, two thirds needed; the old owner can claim the group back within 6 months and the one the members chose stays an admin. These wait until everyone in the group has updated their app (veasna-core #83, #84, #85).

## 0.0.17 — 2026-12-20

- Make your own sticker packs: "Make a sticker pack" in the sticker panel. Pick pictures; the app makes each one a 512 px sticker. Give each an emoji and, if you like, search words, then publish. Your relays keep the pack without any server, and anyone you send its stickers to can see them and add the pack. Your packs show in the panel, where you can edit them or take them down. A pack whose stickers were first published by someone else shows ⚠ on them and a note.
- Stickers: the 🙂 button by the message box opens a sticker panel with your recent and favourite stickers, the built-in Fluent 3D pack and packs you added from a Nokor IM server, with search by word or emoji; long-press a sticker to keep it as a favourite. Typing one emoji alone suggests matching stickers. A sticker shows as a large picture, opens its pack when tapped, and shows its emoji until its file is here and checked. Settings → About lists the pack's licence.

## 0.0.1-test.6 — 2026-12-15

- No size limit on files any more: a file is read, sent, saved and shared a part at a time, so even a very large one never has to fit in the phone's memory. Files shared into the app from other apps go the same way. Forwarding a file no longer makes a second copy (veasna-core #66).

## 0.0.1-test.5 — 2026-12-15

- Big files: you can now send files up to 512 MB from a phone (was 64 MB). Files over 32 MB go in parts and carry on from where they stopped; a file on its way shows how many parts are here.
- A large file (10 MB and up) shows a small red note while it travels: it goes straight between your two devices, not through a server, so it can take a while and may stop on a slow or unstable internet, and it carries on by itself while you're both online.
- The ticks of a file message are honest now: delivered and read show only once the whole file arrived. A file sent while the other person was offline now arrives when they come back (veasna-core #65).

## 0.0.1-test.4 — 2026-12-15

- A contact request sent while offline no longer stays on "waiting": it goes again as soon as you're online (veasna-core 3bb0c6f, issue veasna-core#62).
- Replies, reactions, edits and deletes now reach Nokor IM and come back from it: a reply shows its quote on both sides (veasna-core #58).
- Online and last seen: a chat shows "online", "last seen 5 min ago" or "last seen recently" under the contact's name, checked every minute while it is open. Settings → *Last seen & online* sets who can see yours (Everybody, My contacts, Nobody; with Nobody you see nobody's). In the background the app tells your relays you are away (core #56).
- Long chats with many photos stay light: a photo opens only while it is on screen, at the size it is shown instead of full size, and off the main thread so scrolling stays smooth. Photos you scroll back to show at once.

## 0.0.1-test.3 — 2026-12-14

- Uses less battery in the background: while Veasna isn't on screen it stops announcing itself on the Wi-Fi and checks in every 2 minutes instead of every 30 s. Messages still arrive, and it catches up at once when you open it.
- Albums: photos and videos someone sent together show as one grid with the caption under it, as in Nokor IM; Delete removes the whole album. Long messages over 4,096 characters go as several messages, and Nearby now finds iPhones and iPads.

## 0.0.1-test.2 — 2026-12-14

- Add from a link (the link button at the top of Chats): paste a Veasna link or scan its QR code and see what it is before anything happens: a contact (their identity to compare, and a request to send), a relay admin invite (link the relay), or a new device asking to join. veasna:// links opened from other apps land here too. Pairing codes stay under Add contact.
- Relays you run shows in Settings only once a relay is linked, and linking moved to Add from a link. When one of your devices links a relay, your other devices get access by themselves, each with a key of its own.
- A relay's Overview shows devices online now with the day's and month's highest, and a Devices online chart (relays from this version on). Engine d26305a.
- Relays you run (Settings): link a Veasna relay you host with the invite its host prints (scan the code or paste the link), then see how it is doing, who uses how much of its mail space (sizes and times, never messages or senders), its admins and its log, and keep it tidy: clear or remove a mailbox, block an account or device, reload, remove expired mail, invite or remove admins. Engine 3d015fa.
- Share to Veasna Lite from any app: files (one or many) can now go to one of your own devices nearby with Quick Drop, as well as to a chat.
- Nearby (the hotspot button on the chat list): chat with people on the same Wi-Fi who have Nearby open, in Veasna Lite or Nokor IM, with no account shared and nothing kept. Choose a name and emoji, be visible while the screen is open (or 30 minutes more), wave, accept, ignore or block a wave, chat, and Add as contact when both of you tap it.
- Quick Drop is now only between your own devices, as in Nokor IM: the page lists your other devices on the Wi-Fi, and anyone else's drop is declined (send files to other people in a chat). The "Take these files?" question is gone; a notification says when files from your other device are in Downloads.
- Quick Drop: the devices button above the chats opens a page that lists your own devices and contacts on the same Wi-Fi (Veasna Lite or Nokor IM). Send them files or a whole folder with no internet and no size limit, and see each drop's progress. Files you take go to Downloads › Veasna Quick Drop. Your own devices' drops are saved at once; a contact's drop asks you first (a notification if the app is closed) and is declined after 60 seconds.
- Quantum-safe signatures: every message is also signed with ML-DSA, as Nokor IM does, and contacts whose app signs this way are checked (engine update).
- Group chats of up to 50 people that work with ImCloud and Nokor IM groups: a New group button on Chats, a group page to rename it, add or remove people and leave, the sender's name above each message, and notifications that say who wrote in which group. Engine 25701af.
- Quantum-safe keys: messages to a contact whose app publishes a quantum-safe key are wrapped with it too, and their profile says in words whether they are quantum-safe, partly or not yet.
- Voice messages: the microphone button (shown while the message box is empty) records AAC; Send or Cancel. Voice messages play in the chat with a waveform you can tap or move through with TalkBack, 1×/1.5×/2× speed and a dot until they are played. The phone asks for the microphone only the first time you record. Core 7cc30e4.
- Member directory: Add contact → Directory finds people by @@name (or, from Trusted, by part of a name), and Settings → Member directory lets you choose whether people can also find you by your name and see your picture. Your @@name and contacts' names show who vouches for them, with Save certificate. The phone does the account's daily reputation tasks only when no better device does (it ranks higher on Wi-Fi and charging). Core update: relay addresses ending in /relay are dialled by their base address.
- Faster delivery: the app tells its relays it is online, asks where a contact is online when it can't reach them, and your link names two relays (home and backup).

## 0.0.1-test.1 — 2026-12-12

- The first Android app: create an account, restore it from 24 words, or link this phone to an account on another device; add contacts by QR code, link or 8-digit code, or chat with Jassica, the test contact; messages, replies, reactions, edits, deletes, read ticks, forwarding, files and pictures; profiles, badges, reputation, endorsements and `@@names`; search, block and unblock; notifications; staying connected in the background.
