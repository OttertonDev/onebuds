# Hardware

Devices and firmware builds OneBuds has actually been run against. Protocol work is
easy to get subtly wrong, so this records what was verified on real hardware and on
what build.

## Verified

| Role | Device | OS | Build | Notes |
|---|---|---|---|---|
| Watch | Xiaomi Watch 2 Pro (`M2234W1`) | Wear OS 5.0 (Android 14 / API 34) | `AW2A.240903.001.XM128S` | |
| Watch | Samsung Galaxy Watch 5 | Wear OS 4 (API 33) | — | Sets the `:wear` minSdk floor |
| Watch | Google Pixel Watch (1st gen) | Wear OS 4 (API 33) | — | Fast enough to be the preferred UI test device |
| Phone | Samsung Galaxy S25+ | Android 15 | — | |
| Buds | Samsung Galaxy Buds3 FE | — | — | Target model for the first working build |

Three watches across two Wear OS versions (4 and 5) is enough to catch a platform
regression rather than only testing the newest one.

## Untested

Everything else. The protocol notes were written from published documentation, not
from captures taken on the devices above. Where a wire detail has not been confirmed
on real hardware, `docs/PROTOCOL.md` says so.

## Recording a capture

When adding a capture from real hardware, note the device, OS build, and firmware
version alongside it. A field that parses on one firmware and not another is a fact
worth having in writing.
