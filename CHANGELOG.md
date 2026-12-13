# Changelog

Plain-language notes for people who use or build Veasna Lite for Android. Newest first.

## Unreleased

- Quick Drop is now only between your own devices, as in Nokor IM: the page lists your other devices on the Wi-Fi, and anyone else's drop is declined (send files to other people in a chat). The "Take these files?" question is gone; a notification says when files from your other device are in Downloads.
- Quick Drop: the devices button above the chats opens a page that lists your own devices and contacts on the same Wi-Fi (Veasna Lite or Nokor IM). Send them files or a whole folder with no internet and no size limit, and see each drop's progress. Files you take go to Downloads › Veasna Quick Drop. Your own devices' drops are saved at once; a contact's drop asks you first (a notification if the app is closed) and is declined after 60 seconds.
- Quantum-safe signatures: every message is also signed with ML-DSA, as Nokor IM does, and contacts whose app signs this way are checked (engine update).
- Group chats of up to 50 people that work with ImCloud and Nokor IM groups: a New group button on Chats, a group page to rename it, add or remove people and leave, the sender's name above each message, and notifications that say who wrote in which group. Engine 25701af.
- Quantum-safe keys: messages to a contact whose app publishes a quantum-safe key are wrapped with it too, and their profile says in words whether they are quantum-safe, partly or not yet.
- Voice messages: the microphone button (shown while the message box is empty) records AAC; Send or Cancel. Voice messages play in the chat with a waveform you can tap or move through with TalkBack, 1×/1.5×/2× speed and a dot until they are played. The phone asks for the microphone only the first time you record. Core 7cc30e4.
- Member directory: Add contact → Directory finds people by @@name (or, from Trusted, by part of a name), and Settings → Member directory lets you choose whether people can also find you by your name and see your picture. Your @@name and contacts' names show who vouches for them, with Save certificate. The phone does the account's daily reputation tasks only when no better device does (it ranks higher on Wi-Fi and charging). Core update: relay addresses ending in /relay are dialled by their base address.
- Faster delivery: the app tells its relays it is online, asks where a contact is online when it can't reach them, and your link names two relays (home and backup).
- The first Android app: create an account, restore it from 24 words, or link this phone to an account on another device; add contacts by QR code, link or 8-digit code, or chat with Jassica, the test contact; messages, replies, reactions, edits, deletes, read ticks, forwarding, files and pictures; profiles, badges, reputation, endorsements and `@@names`; search, block and unblock; notifications; staying connected in the background.
