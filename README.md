# OneBuds

**A Galaxy Buds manager for non-Samsung Wear OS watches.**

Samsung's Galaxy Wearable only runs on Galaxy watches and Galaxy phones. If you wear a
Pixel Watch, Xiaomi Watch, or any other Wear OS device, there is no official way to see
your Galaxy Buds' battery, switch noise modes, or tune the sound from your wrist. OneBuds
is that missing manager.

It runs on the watch — with a companion Android phone when one is paired — and its UI is
modeled on Samsung's own Galaxy Wearable / One UI Watch so the controls look and behave the
way the buds' settings are meant to be presented.

> **Warning:** This app is extremely unstable. Expect crashes and broken features.
>
> Early development. Not released yet. The real app icon will be added later.

## Supported earbuds

**Compatible and tested:**

- Galaxy Buds FE
- Galaxy Buds3 FE

**Untested** — expected to work per the upstream protocol project, but not guaranteed and
not supported:

- Galaxy Buds 4 Pro
- Galaxy Buds 4
- Galaxy Buds 3 Pro
- Galaxy Buds 3
- Galaxy Buds 2 Pro
- Galaxy Buds 2

Untested models may work partially or not at all. Please do not expect support when using
them.

## What you can do from your watch

- See battery level for the left bud, right bud, and charging case
- Switch between noise cancelling, ambient sound, and off
- Adjust ANC and ambient level (on models that expose it)
- Pick an equalizer preset, and edit a custom equalizer on supported models
- Toggle conversation detection and ambient sound during calls (where supported)

The watch can run standalone, and can also take the buds link through a paired phone when
one is present.

## How it works

The buds accept exactly **one** manager connection at a time. Whatever device holds that
link is the only one that can see battery, change noise control or touch the equalizer.
OneBuds is built around that constraint: the phone holds the buds and relays them to the
watch when both are around, and the watch takes the link for itself when the phone is out
of reach.

```
        Galaxy Buds
             │  one RFCOMM control channel, one holder
             ▼
      Phone (Android)  ◄──── Wearable Data Layer ────►  Watch (Wear OS)
      holds the link                                  relays commands,
      publishes state                                 takes over when
                                                      the phone is gone
```

- **The phone is the anchor.** It owns the buds connection whenever it can.
- **The watch is a full remote.** Battery, noise control, equalizer and the rest are
  available on the watch while the phone is connected — the watch does not need its own
  Bluetooth link to the buds.
- **Ownership is explicit.** A small lease decides which side may open the socket. Only one
  side may hold it at a time, and handover is a handshake rather than a race.
- **Standalone still works.** With no phone around, the watch connects to the buds directly.

## Modules

| Module | What it is |
|---|---|
| `:protocol` | The buds' wire format: framing, checksums, status parsing. Pure Kotlin, no Android, fully unit-tested. |
| `:transport` | The only module that touches Bluetooth: RFCOMM sockets and the connection lifecycle. |
| `:relay` | Phone ↔ watch vocabulary, plus the rules for who owns the buds. |
| `:app` | Android phone app. |
| `:wear` | Wear OS app. |

`docs/PROTOCOL.md` records the wire format OneBuds implements, so the protocol layer can be
read and tested against a written specification.

## Requirements

| | Version | API |
|---|---|---|
| Phone | Android 13 and above | 33 |
| Watch | Wear OS 4 and above | 33 |
| Build | JDK 21, Android SDK 37 | |

Both floors are API 33 — Android 13, and Android 13 is the base of Wear OS 4. That
covers Wear OS 4, 5 and 6 watches rather than only the newest ones, which matters
because Wear OS 4 hardware is still perfectly capable and there is no API-34 feature
this app needs.

Wear OS 3 and 3.5 watches (API 30) are **not** supported. That platform is
effectively retired: Fossil left the smartwatch market in 2024 and those devices
never received a newer Wear OS.

```sh
./gradlew :protocol:test        # wire format tests, no device needed
./gradlew :app:assembleDebug
./gradlew :wear:assembleDebug
```

## Credit

OneBuds is inspired by **[BudBuddy](https://github.com/BenEgeDeniz/BudBuddy)** by Ben Ege
Deniz, an open-source Galaxy Buds manager for Android, and thanks to it for showing that
these buds could be managed by an independent app at all. Its phone-side feature set is the
reference for what a complete buds app looks like. OneBuds starts from a different premise —
that the phone and the watch should share one pair of buds rather than compete for it — and
is implemented independently.

Wire-protocol facts are also drawn from the documented work of
**[GalaxyBudsClient](https://github.com/timschneeb/GalaxyBudsClient)** by Tim Schneeberger and
from publicly published Galaxy Buds protocol notes. Facts about how a device behaves are not
owned; the implementation here was written from those facts, and the specification used is
committed in `docs/PROTOCOL.md` so that claim is checkable.

OneBuds is not affiliated with, endorsed by, or sponsored by Samsung Electronics Co., Ltd.

## License

MIT License. See [LICENSE](LICENSE).

This project was written from scratch. It contains no code from BudBuddy or any other
Galaxy Buds project; those projects are credited above as inspiration and as sources of
documented protocol facts.
