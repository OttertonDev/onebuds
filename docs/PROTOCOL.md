# Samsung Galaxy Buds serial protocol — implementation notes

These notes exist so OneBuds can be implemented from documented facts about the
device rather than from another project's source. The wire details below are
observable behaviour of the hardware: byte values, frame delimiters, offsets and
message ids. They are recorded here so the implementation in `:protocol` has a
specification it can be checked against and tested against.

Everything in `:protocol` is written from this document. The battery and
placement layout is cross-checked against BudBuddy's `BudsPacketParser.kt`
(BenEgeDeniz/BudBuddy, GPLv3), the upstream reference for these offsets; no
upstream code is copied into OneBuds.

## Transport

Classic Bluetooth, RFCOMM. The buds expose several RFCOMM service records. The
manager/control channel is **not** the generic SPP record; on current firmware it
is a dedicated record advertised with the UUID:

```
2e73a4ad-332d-41fc-90e2-16bef06523f2
```

A device must be bonded in the OS first. Exactly **one** control session may be
held at a time; a second concurrent holder causes the buds to accept and then
immediately drop the link.

## Frame format

```
offset  size  field
0       1     SOM            0xFD
1       2     header         little-endian uint16
3       1     message id     uint8
4       n     payload        n bytes
4+n     2     CRC16          little-endian uint16
6+n     1     EOM            0xDD
```

`header`:

```
bits 0-9    size = 1 (message id) + payload length + 2 (CRC)
" " 10-11   reserved
" " 12      type     0 = request, 1 = response
" " 13      fragment 0 = whole message, 1 = first of a fragmented message
" " 14-15   reserved
```

Total frame length = `7 + payloadLength`.

CRC16 is computed over the **message id and payload only** — not over SOM, the
header, the CRC itself, or EOM. OneBuds emits CRC-16/XMODEM (init `0x0000`,
polynomial `0x1021`, no reflection, no final xor). The zero init follows the
direction of BudBuddy's `SppPacketEncoder`; the implementation is independent.
The inbound variant is still unconfirmed; the receive path tolerates a CRC
mismatch and logs it rather than dropping the frame, because a dropped status
frame is worse than a frame accepted with a logged warning.

## Message ids used by v0.1

Request direction (app -> buds):

| id | name | payload |
|---|---|---|
| `0x26` | get all data | empty |
| `0x86` | equalizer preset | 1 byte preset index |
| `0x89` | custom equalizer table | 1 byte band count + n signed byte gains |
| `0x78` | noise control | 1 byte mode |
| `0x84` | ambient volume | 1 byte level |
| `0x83` | noise reduction level | 1 byte level |
| `0x8F` | hearing enhancements (stereo balance) | 1 byte, 16 = centre |
| `0x6C` | pause media when one bud removed | 1 byte 0/1 |
| `0x6E` | in-ear detection for calls | 1 byte |
| `0x6F` | noise control with one earbud | 1 byte 0/1 |
| `0x8B` | sidetone / ambient during calls | 1 byte 0/1 |
| `0x8A` | conversation detection | 1 byte 0/1 |
| `0xA0` | find my earbuds, start | empty |
| `0xA6` | find my earbuds, start while worn | empty |
| `0xA1` | find my earbuds, stop | empty |
| `0xA2` | mute earbud | 2 bytes, left then right |

Earliest id table verified against `galaxy-buds-control` (message ids mirrored
there from GalaxyBudsClient) and PairFree's published protocol notes. The
`0xA0`/`0xA1`/`0xA2`/`0x8A` ids above are the decimal `160`/`161`/`162`/`138`
seen in the wild.

Response direction (buds -> app):

| id | name |
|---|---|
| `0x60` | extended status (older firmware) |
| `0x61` | extended status update |
| `0x77` | noise control change notification |
| `0x26` | get-all-data reply (firmware string, temperatures) |
| `0xC2` | spatial audio quaternion stream |
| `0xC3` | spatial audio control acknowledgement |

## Status payload (id `0x61`), offsets used by v0.1

Offsets are byte indices into the payload. The battery/placement block is read
when the payload is longer than 7 bytes, matching BudBuddy's
`BudsPacketParser.kt`. Payload length varies by model, so an exact length is not
a gate.

| offset | meaning |
|---|---|
| 2 | left battery percent |
| 3 | right battery percent |
| 6 | placement nibbles |
| 7 | case battery percent |
| 12 | noise control mode |
| 23 | ambient volume level |
| 24 | anc level |
| 26 | conversation detection enabled |

Battery bytes must be 0..100; anything outside that range is reported unknown.
Case `0` is also unknown. A 60-byte Buds3 FE capture reads 100/98/73 at offsets
2/3/7. Case battery is only reported when a placement nibble says a bud is in
the case; otherwise the case value is not meaningful and is reported unknown.

Charging follows BudBuddy's `BudsPacketParser.kt`. The 0x61 charging byte is
size-dependent: offset 42 for a 62-byte payload, 43 for 44/64-byte, 36 for
37/41-byte, and 43 as the fallback for payloads of at least 44 bytes. The loaded
bits are `0x01`/`0x10` for the left bud, `0x02`/`0x04` for the right bud and
`0x01`/`0x02` for the case. Left/right charging is only true when that bud's
placement nibble is `3` (case) or `4` (closed case); case charging is true when
a bud is in the case and the case bits are set. If the payload has no charging
byte the charging fields are `null` (unknown). Charging is live state: it is not
persisted, and `BudsStatus.merge` takes the charging fields from the newest
update, so an absent or stale charging byte clears the glyph rather than keeping
an old `true`.

## Status payload (id `0x60`), legacy offsets

Offsets are cross-checked against BudBuddy's `BudsPacketParser.kt`; no `0x60`
frame has been captured locally yet. The battery/placement block is read when
the payload is longer than 6 bytes.

| offset | meaning |
|---|---|
| 1 | left battery percent |
| 2 | right battery percent |
| 5 | placement nibbles |
| 6 | case battery percent |
| 7 | charging flags — not battery |

The same 0..100 range check and in-case rule as `0x61` apply. Charging is at
payload offset 7 when the payload is longer than 7 bytes, using the same bit
rules as `0x61`.

Placement byte, shared by `0x60` and `0x61`:

```
high nibble  left state
low nibble   right state

0  disconnected
1  wearing
2  idle (not worn)
3  in case
4  closed case
other  unknown
```

`leftWorn`/`rightWorn` are true only for state `1`; known non-wearing states are
false and unknown nibbles stay unknown. Case battery is reported only when
either nibble is `3` or `4`.

Noise control mode values:

```
0x00 off
0x01 noise cancelling
0x02 transparent / ambient
0x03 adaptive
```

## Equalizer preset indices (id `0x86`)

```
0x00 normal
0x01 bass boost
0x02 soft
0x03 dynamic
0x04 clear
0x05 treble boost
0x07 custom (slot 1)
```

Custom slots 2 and 3 exist on models that support them; the exact payload byte
for each slot is model-dependent and is not enabled in v0.1.

## What is deliberately not implemented

- Firmware update traffic, factory reset, and any destructive message.
- Spatial audio / IMU streaming (`0xC2`), which is a battery-expensive stream.
- Head-gesture recognition.
- Multipoint control: the buds' own connection behaviour is not changeable from
  the app.

## Ownership

Opening the socket is what makes the buds adopt a link, and only one holder is
possible. `:relay` owns the rules for who gets to open it. Do not open a socket
from an ad-hoc code path.
