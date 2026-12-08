# OneBuds

Control your Galaxy Buds from your watch — even while they are connected to your phone.

OneBuds is a companion for Samsung Galaxy Buds on Android and Wear OS. The problem it
exists for is simple: the buds accept exactly **one** manager connection at a time. Whatever
device holds that link is the only one that can see battery, change noise control or touch
the equalizer. A watch that opens its own connection while the phone holds the buds either
fails or knocks the phone off.

OneBuds is built around that constraint instead of working around it. The phone holds the
buds and relays them to the watch, so both surfaces can drive the same pair. When the phone
is out of reach, the watch takes the link for itself.

> Early development. Nothing here is released yet.

## How it works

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
| Watch | Wear OS 5.0 and above | 34 |
| Build | JDK 21, Android SDK 37 | |

Wear OS 5 is built on Android 14, so the two floors sit on the same scale: the watch
starts one Android version above the phone. They are separate APKs on separate devices,
so the two numbers are independent — the phone floor is lower only because Android 13
phones are still common, while Wear OS 5 is where the platform's power work landed.

**Choosing Wear OS 5 as the floor excludes Wear OS 4 watches (API 33).** Nothing in the
design needs an API-34-only feature, so lowering `:wear` to 33 is a one-line change if
that trade-off ever needs revisiting.

```sh
./gradlew :protocol:test        # wire format tests, no device needed
./gradlew :app:assembleDebug
./gradlew :wear:assembleDebug
```

## Credit

OneBuds is inspired by **[BudBuddy](https://github.com/BenEgeDeniz/BudBuddy)** by Ben Ege
Deniz, an open-source Galaxy Buds manager for Android. BudBuddy showed that these buds could
be managed by an independent app at all, and its phone-side feature set is the reference for
what a complete buds app looks like. OneBuds starts from a different premise — that the
phone and the watch should share one pair of buds rather than compete for it — and is
implemented independently.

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
