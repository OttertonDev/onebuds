# OneBuds Wear UI redesign map (Figma -> Compose)

Source: Figma `Samsung Watch`, file key `Hbd8hhEsqIdnbgc1nRVbR0`, page `0:1`.
Sampled 2026-12-13 with `get_metadata`, `get_design_context`, `get_screenshot`,
`get_motion_context` and the exported SVG paths. Design coordinates below are
Figma pixels; the watch frame is 466 x 466 px. The Compose implementation uses
1 dp = 2 Figma px (466 px screen = 233 dp).

Scope: **Wear UI only**. Protocol, transport, confirmation logic, the capability
table and EQ wire bytes are not changed by this pass.

## Sampled visual tokens

| Token | Figma value | Use |
|---|---|---|
| Background | `#000000` | all screens |
| Primary blue | `#387AFF` (connection buttons sampled as `#377AFF`) | selected states, arcs, ticks, toggles |
| Card surface | `#2E2E2E` | every card/capsule |
| Text primary | `#FFFFFF` | titles, labels |
| Text secondary | `#B8B8BF` | section titles, subtitles |
| Divider | `#FFFFFF` at 12% | EQ row separators |
| Radio outline (unselected) | `#8A8A91` | EQ rows |
| Slider unselected dot | `#ABABAB` | slider end dots |
| Forget device text | `#FF6B6B` | Device section |
| ANC arc / max tick | `#E65B17` | ANC level screens |
| Charging arc | `#30D158` | battery arc (no charging field in status) |
| Level-card ring track | `#595961` | 32 dp ring |
| Crown indicator inactive | `#387AFF` at 50% | right edge |
| Crown indicator active | `#387AFF` + 50% halo | right edge |
| Divider width | 262 x 2 px | EQ rows |
| Toggle track | 76 x 44 px, radius 22 | 38 x 22 dp |
| Toggle knob | 44 px | 22 dp |
| Slider track | 280 x 40 px, radius 20 | 140 x 20 dp |
| Slider thumb | 88 px | 44 dp |
| Battery arc | 102.7 x 70.2 px | 51.35 x 35.1 dp |
| Crown/bezel arc | 319.5 x 289.6 px, stroke 42.12 px | 159.75 x 144.8 dp, stroke 21.06 dp |
| Bezel tick | 20 x 10 px, radius 2.5 | 10 x 5 dp |

Text styles sampled from Figma:

| Style | Figma | Compose |
|---|---|---|
| Screen title | Roboto Medium 40/48 px | 20 sp / 24 sp, Medium |
| Body / subtitle | Roboto Regular 28/34 px | 14 sp / 17 sp |
| Section title | Roboto Medium 32/38 px, `#B8B8BF` | 16 sp / 19 sp, Medium |
| Card row label | Roboto Regular 32/38 px | 16 sp / 19 sp |
| Button label | Roboto Medium 28/34 px | 14 sp / 17 sp |
| Level-screen label | Roboto Medium 32/38 px | 16 sp / 19 sp |

---

## 1. Frame inventory
### 1:2 - `Frame 1` - 466 x 2304 - Buds FE connected home, Ambient

Scrolling connected home for a model without level controls (regular Buds FE).
Clock is curved along the top edge.

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Curved clock | `8:132` | `9:41 AM` text path | display-only |
| Device name | `4:2` | `Kirati's Buds FE` | display-only |
| Left battery arc | `8:61` | gauge for L | display-only |
| Left bud icon | `8:64` | bud outline | display-only |
| L label | `8:39` | `L . 57` | display-only |
| Middle battery arc | `8:68` | gauge for R | display-only |
| Middle bud icon | `8:71` | bud outline | display-only |
| R label | `8:41` | `R . 22` | display-only |
| Lightning | `19:214` | charging marker beside R | display-only |
| Case battery arc | `8:73` | gauge for case | display-only |
| Case icon | `8:66` | case outline | display-only |
| Case label | `8:49` | `86` | display-only |
| Noise track | `8:134` | 280 x 40 capsule | slider track |
| Noise thumb | `8:133` | 88 px blue radial thumb at Ambient/center | slider handle |
| Thumb waveform | `91:124` (bars `17:3`-`17:7`) | 5 white bars | display-only |
| Left dot | `8:137` | 24 px `#ABABAB` | stop marker |
| Right dot | `8:135` | 24 px `#ABABAB` | stop marker |
| Mode label | `8:149` | `Ambient sound` | display-only, updates instantly |
| Equalizer title | `9:178` | `Equalizer` | display-only |
| EQ card | `10:180` | 390 x 696 capsule | container |
| Normal row | `13:3` label, `22:10` ring, `22:11` dot | selected radio + `Normal` | radio |
| Bass boost row | `13:4`, `13:5` | unselected radio + label | radio |
| Soft row | `13:7`, `13:8` | unselected radio + label | radio |
| Dynamic row | `13:10`, `13:11` | unselected radio + label | radio |
| Clear row | `13:13`, `13:14` | unselected radio + label | radio |
| Treble boost row | `13:16`, `13:17` | unselected radio + label | radio |
| EQ dividers | `10:181`, `13:6`, `13:9`, `13:12`, `13:15` | 262 x 2 px, 12% white | display-only || More settings title | `20:19` | `More settings` | display-only |
| One-earbud row | card `20:20`, label `20:21`, track `20:22`, knob `20:23` | `Noise control with one earbud`, On | toggle |
| Ambient-during-calls row | `20:25`, `20:26`, `20:27`, `20:28` | `Ambient sound during calls`, On | toggle |
| In-ear-calls row | `20:30`, `20:31`, `20:32`, `20:33` | `In-ear detection for calls`, On | toggle |
| Device title | `20:49` | `Device` | display-only |
| Change device | `20:50`, `20:51` | grey capsule + label | tappable |
| Disconnect | `20:52`, `20:53` | grey capsule + label | tappable |
| Forget device | `20:54`, `20:55` | grey capsule + red label | tappable |

**Sampled conflict:** the capability table in `BudsCapabilities.kt` says regular
Buds FE has no EQ presets, but this frame shows an Equalizer card. Per the
prompt, the code capability table wins: the shipped UI hides EQ on Buds FE.
This is recorded in Open Questions.
### 19:219 - `Frame 2` - 466 x 2534 - Buds3 FE connected home, ANC

Same home plus a Noise control section and ANC level card; slider thumb at the
ANC/right stop; label `Active Noise cancelling mode`.

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Device name | `19:220` | `Kirati's Buds3 FE` | display-only |
| Left battery arc | `19:233` | L gauge | display-only |
| Left bud icon | `30:365` | bud outline | display-only |
| L label | `19:221` | `L . 57` | display-only |
| Middle battery arc | `19:224` | R gauge | display-only |
| Middle bud icon | `30:370` | bud outline | display-only |
| R label | `19:222` | `R . 22` | display-only |
| Case battery arc | `19:230` | case gauge | display-only |
| Case icon | `19:238` | case outline | display-only |
| Case label | `19:229` | `86` | display-only |
| Lightning | `19:271` | charging marker | display-only |
| Noise track | `19:241` | capsule | slider track |
| Noise thumb | `19:242` (waveform `34:14`) | thumb at ANC/right | slider handle |
| Left dot | `19:244` | 24 px dot | stop marker |
| Middle dot | `19:243` | 24 px dot | stop marker |
| Mode label | `19:223` | `Active Noise cancelling mode` | display-only, instant || Noise control title | `19:272` | `Noise control` | display-only |
| Noise levels card | `26:10` | 390 x 110 capsule | tappable |
| Level ring track | `28:15` | 64 px grey ring | display-only |
| Level ring arc | `28:16` | blue 270-degree arc, level 4 of 4 | display-only |
| Level card icon | `30:352` | pulse/amplify glyph | display-only |
| Level card label | `19:280` | `ANC level` | display-only |
| Equalizer title/card | `19:245`, `19:246` | as Frame 1 | display-only |
| EQ selected Normal | `19:248`, `19:249`, label `19:250` | selected radio | radio |
| EQ other rows | `19:251`/`19:252`, `19:254`/`19:255`, `19:257`/`19:258`, `19:260`/`19:261`, `19:263`/`19:264` | labels + radios | radio |
| EQ dividers | `19:247`, `19:253`, `19:256`, `19:259`, `19:262` | 12% white | display-only |
| More settings | `19:285` + rows `19:286`-`19:297` | 3 On toggles | toggles |
| Device | `19:311` + rows `19:312`-`19:317` | change/disconnect/forget | tappable |

### 91:37 - `Frame 3` - 466 x 2534 - Buds3 FE connected home, Ambient

Identical structure to Frame 2; sampled state differences are the slider
position, mode label, and Noise levels card.

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Device name | `91:38` | `Kirati's Buds3 FE` | display-only |
| Left battery arc/icon/label | `91:50`, `91:53`, `91:39` | L gauge | display-only |
| Middle battery arc/icon/label | `91:42`, `91:45`, `91:40` | R gauge | display-only |
| Case battery arc/icon/label | `91:47`, `91:54`, `91:46` | case gauge | display-only |
| Lightning | `91:81` | charging marker | display-only |
| Noise track | `91:57` | capsule | slider track |
| Noise thumb | `91:119` (waveform `91:125`) | thumb at Ambient/center | slider handle |
| Dots | `91:60`, `91:117` | end dots | stop markers |
| Mode label | `91:41` | `Ambient sound` | display-only, instant || Noise control title | `91:82` | `Noise control` | display-only |
| Noise levels card | `91:103` | 390 x 110 capsule | tappable |
| Level ring track/arc | `91:104`, `91:105` | blue 270-degree arc, level 3 of 4 | display-only |
| Ambient icon | `91:132` | waveform glyph | display-only |
| Level card label | `91:106` | `Ambient level` | display-only |
| EQ title/card | `91:61`, `91:62` | as Frame 1 | display-only |
| EQ rows | selected `91:64`, `91:65`, label `91:66`; others `91:67`-`91:80` | radios | radios |
| EQ dividers | `91:63`, `91:69`, `91:72`, `91:75`, `91:78` | 12% white | display-only |
| More settings | `91:83`-`91:95` | 3 On toggles | toggles |
| Device | `91:96`-`91:102` | device actions | tappable |

### 35:130 - `New - Disconnected` - 466 x 466

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Clock | `35:133` | curved `9:41 AM` | display-only |
| Title | `35:131` | `Buds Manager` (Figma placeholder) | display-only |
| Subtitle | `35:132` | `Control your earbuds with your watch.` | display-only |
| Bluetooth Settings pill | `35:134`, label `35:135` | 295 x 75 px blue capsule | tappable |

### 34:17 - `Saved - Disconnected` - 466 x 466

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Clock | `34:38` | curved clock | display-only |
| Device name | `34:18` | device name | display-only |
| Subtitle | `34:95` | `Your earbuds aren't connected to your watch.` | display-only |
| Connect pill | `34:98`, `34:99` | 247 x 75 px blue capsule | tappable |
| Change Device pill | `34:101`, `34:102` | 247 x 75 px grey capsule | tappable |
### 35:141 - `Saved - Connecting` - 466 x 466

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Device name | `35:142` | device name | display-only |
| Subtitle | `35:143` | disconnected subtitle | display-only |
| Loading spinner | `40:17`; dots `40:30` blue top, `40:42` blue right, `40:54` blue bottom, `40:18` green | 51 px four-dot spinner, 3.2 s linear loop | display-only |
| Connecting text | `35:146` | `Connecting...` | display-only |
| Change Device pill | `35:147`, `35:148` | grey capsule | tappable |

### 36:158 - `Saved - Failed` - 466 x 466

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Clock | `36:161` | curved clock | display-only |
| Device name | `37:173` | device name | display-only |
| Error text | `37:171` | `Couldn't connect, Check the Bluetooth connection and try again.` | display-only |
| Bluetooth Settings pill | `36:163`, `36:164` | 287 x 75 px blue capsule | tappable |

### 35:104 - `Saved - Change Device` - 466 x 466

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Clock | `35:107` | curved clock | display-only |
| Header | `35:106` | `Saved device` | display-only |
| First device card | `35:113` | 390 x 116 capsule | tappable |
| First device icon | `35:121` | buds outline | display-only |
| First device name | `35:114` | `Kirati's Buds FE` | display-only |
| Last used | `35:139` | `Last used` | display-only |
| Second device card | `35:115` | 390 x 116 capsule | tappable |
| Second device icon | `35:127` | buds3 outline | display-only |
| Second device name | `35:116` | `Kirati's Buds3 FE` | display-only |
### 39:241 - `Saved - Change Device - Connecting` - 466 x 466

| Element | Node id | Shows | Kind |
|---|---|---|---|
| Header | `39:242` | `Saved device` | display-only |
| Connecting card | `39:244` | capsule | display-only while connecting |
| Connecting device name | `39:245` | device name | display-only |
| Other device icon/name | `39:248`, `39:247` | other saved device | tappable |
| Loading spinner | `39:267`; dots `39:302`, `39:337`, `39:372`, `39:407` | 70 px four-dot spinner | display-only |
| Connecting sublabel | `39:250` | `Connecting...` | display-only |

### Crown level screens - 466 x 466

| Frame | Node id | Purpose |
|---|---|---|
| Ambient volume crown INACTIVE | `27:10` | Ambient level, resting; dim right indicator |
| ANC level crown INACTIVE | `27:16` | ANC level, resting; dim right indicator |
| Ambient volume crown ACTIVE | `45:612` | Ambient level while crown rotates; indicator highlighted |
| ANC level crown ACTIVE | `45:629` | ANC level while crown rotates; indicator highlighted |

Shared elements:

| Element | Node ids | Shows | Kind |
|---|---|---|---|
| Title | `27:11`, `27:17`, `45:613`, `45:630` | `Ambient volume` / `ANC level` at y=340 px | display-only |
| Arc track | `19:323`, `19:337`, `45:614`, `45:631` | 319.5 x 289.6 px, white 30% | display-only |
| Arc progress | `19:324`, `19:338`, `45:615`, `45:632` | 230.6-degree gauge arc, blue for Ambient / `#E65B17` for ANC | display-only |
| Ambient icon | `30:345`/`30:346`, `45:616`/`45:622` | 5 white waveform bars | display-only |
| ANC icon | `19:342`, `45:635` | pulse/amplify glyph | display-only |
| Crown indicator | `44:531`, `44:532`, `45:638` | 22 x 93 px right-edge bar | display-only |
| Crown halo (ACTIVE) | `45:639` | 26 x 102 px 50% blue behind bar | display-only |
### Bezel level screens - 466 x 466

| Frame | Node id | Purpose |
|---|---|---|
| Ambient volume bezel INACTIVE | `45:567` | Ambient level, no ticks |
| ANC level bezel INACTIVE | `45:591` | ANC level, no ticks |
| Ambient volume bezel ACTIVE | `45:536` | Ambient level, ticks visible |
| ANC level bezel ACTIVE | `45:553` | ANC level, ticks visible |

Shared elements:

| Element | Node ids | Shows | Kind |
|---|---|---|---|
| Title | `45:568`, `45:592`, `45:537`, `45:554` | `Ambient volume` / `ANC level` | display-only |
| Arc track | `45:569`, `45:593`, `45:538`, `45:555` | white 30% 230.6-degree gauge arc | display-only |
| Arc progress | `45:570`, `45:594`, `45:539`, `45:556` | blue / orange progress | display-only |
| Ambient waveform | `45:571`, `45:540` (bars `45:541`-`45:545`) | 5 white bars | display-only |
| ANC icon | `45:595`, `45:560` | pulse glyph | display-only |
| Rotary ticks | `47:32` in `45:536`; `47:46` in `45:553` | 5 radial ticks: active blue, current white, inactive white 30%; max-zone tick orange | display-only |
| Tick nodes | `47:19`, `47:22`, `47:25`, `47:28`, `47:31`; `47:33`, `47:36`, `47:39`, `47:42`, `47:45` | 20 x 10 px rounded bars at 5 stops | display-only |

### Notes

| Frame | Node id | Note |
|---|---|---|
| Note - Rotary bezel ticks | `50:20`, text `50:21`/`50:22` | Ticks appear only while the rotating bezel is being used; Samsung rotating-bezel watches only |
| Note - Crown indicator | `52:21`, text `52:22`/`52:23` | Indicator highlights only while the rotating crown is being used; crown watches only |

---
## 2. Link map (X -> Y)

### Navigation and connection

| From (X) | Interaction | To (Y) | Verified? |
|---|---|---|---|
| New - Disconnected `35:130` | tap Bluetooth Settings (`35:134`/`35:135`) | system Bluetooth settings (`Settings.ACTION_BLUETOOTH_SETTINGS`) | code + Figma |
| Saved - Disconnected `34:17` | tap Connect (`34:98`/`34:99`) | Saved - Connecting `35:141` | Figma |
| Saved - Connecting `35:141` | socket opens | connected home: `1:2` (Buds FE), `19:219` (Buds3 FE ANC), `91:37` (Buds3 FE Ambient), or the same layout for other models/modes | code + Figma |
| Saved - Connecting `35:141` | socket fails | Saved - Failed `36:158` - **only if this device has never connected** | code rule |
| Saved - Disconnected `34:17` | tap Change Device (`34:101`/`34:102`) | Saved - Change Device `35:104` | Figma |
| Saved - Change Device `35:104` | tap a device card (`35:113` or `35:115`) | Saved - Change Device - Connecting `39:241` | Figma |
| Saved - Change Device - Connecting `39:241` | socket opens | connected home for the selected model/mode | code + Figma |
| Saved - Change Device - Connecting `39:241` | socket fails | Saved - Failed `36:158` - only for a never-connected device | code rule |
| Saved - Failed `36:158` | tap Bluetooth Settings (`36:163`/`36:164`) | system Bluetooth settings | code + Figma |
| Connected home | tap Change device (`20:50`/`19:312`/`91:97`) | Saved - Change Device `35:104` | Figma |
| Connected home | tap Disconnect (`20:52`/`19:314`/`91:99`) | Saved - Disconnected `34:17` | Figma |
| Connected home | tap Forget device (`20:54`/`19:316`/`91:101`) | New - Disconnected `35:130` when no saved devices remain; otherwise Saved - Disconnected for the next saved device | **UNVERIFIED** in multi-device case |
| Connected home | tap About (added below Forget device) | About overlay/card with attribution + GPLv3 | not in Figma |
| Saved - Connecting | back / Change Device | Change Device picker or cancel attempt | code |
| Change Device picker | edge swipe / back | connected home or Saved - Disconnected | code |
### Connected-home controls

| From (X) | Interaction | To (Y) | Verified? |
|---|---|---|---|
| Noise slider `8:134`/`8:133`, `19:241`/`19:242`, `91:57`/`91:119` | tap/drag to Off stop | `0x78` mode Off; label updates instantly | code + Figma positions |
| Noise slider | tap/drag to Ambient stop | `0x78` mode Ambient; label `Ambient sound` | code + Figma |
| Noise slider | tap/drag to ANC stop | `0x78` mode ANC; label `Active Noise cancelling mode` | code + Figma |
| Noise slider | tap/drag to Adaptive stop (capability models only) | `0x78` mode Adaptive; label `Adaptive` | **UNVERIFIED** (no Figma frame for a 4th stop) |
| Noise levels card `26:10` | tap while ANC | crown level screen `27:16`/`45:629` on crown watches; bezel screen `45:591`/`45:553` on Samsung bezel watches | Figma + heuristic detection |
| Noise levels card `91:103` | tap while Ambient | crown level screen `27:10`/`45:612` on crown watches; bezel screen `45:567`/`45:536` on Samsung bezel watches | Figma + heuristic detection |
| Crown/bezel level screen | rotate input | level changes with hard snap; arc advances; haptic per step; card value updates on return | Figma notes |
| Crown/bezel level screen | back/edge swipe | connected home with the new level | Figma + code |
| EQ row `13:3` etc. | tap | `0x86` preset command; selected ring/dot moves; fire-and-forget, no confirmation UI | code + Figma |
| One-earbud toggle `20:20`/`19:286`/`91:84` | tap | `0x6F` command; knob flips | code builders + Figma |
| Ambient-during-calls toggle `20:25`/`19:290`/`91:88` | tap | `0x8B` command; knob flips | code builders + Figma |
| In-ear-calls toggle `20:30`/`19:294`/`91:92` | tap | `0x6E` command; knob flips | code builders + Figma |
| Conversation detection (added, capability-gated) | tap | `0x8A` command; knob flips from status | code + capability rule, not in Figma |

**Not navigation:** crown/bezel ACTIVE vs INACTIVE (`27:10` vs `45:612`,
`27:16` vs `45:629`, `45:567` vs `45:536`, `45:591` vs `45:553`) is the same
screen with an interaction highlight. Bezel ticks are hidden when not rotating;
the crown indicator is dim when not rotating.
---

## 3. State rules

1. **Black background and curved clock.** All screens use `#000000` and the
   curved clock at the top edge (`8:132`, `34:38`, `35:133`, `36:161`, etc.).
   The clock scrolls with the page on the connected home in Figma; the shipped
   UI keeps it pinned above the scrolling content.
2. **Case battery 0 means unknown.** Case `0` renders `--`, never `0%`. L/R `0`
   remains a valid percentage. Partial status merges never overwrite a known
   value (`BudsStatus.merge`). Affects labels `8:49`, `19:229`, `91:46`.
3. **Persist and restore** battery, mode, ANC level, ambient level, EQ preset
   and active device across launches. Affects `4:2`/`19:220`/`91:38`, battery
   arcs, slider position, level cards, and EQ selection.
4. **Noise UI is instant.** No "sending", "Applying" or "Couldn't confirm"
   text. The mode label (`8:149`, `19:223`, `91:41`) and slider thumb move on
   touch; confirmation/retry stay in the transport background.
5. **Never fail a previously connected device.** Only a device with
   `hasConnected == false` may show `36:158`. After one successful connection,
   disconnects/occupied/socket/read/timeout stay on the controller; commands
   queue and the socket reconnects on the next control.
6. **Level screens.** The big level arc is the Figma gauge: its track and
   progress start at `154.6` degrees and sweep `230.6` degrees clockwise,
   leaving the bottom gap open; max fills that gauge, never a full circle.
   The 32 dp level-card ring on the connected home is the exception: it starts
   at the top (`270` degrees) and sweeps anti-clockwise through a full `-360`
   degree loop, closing at max. At level 0 both rings draw a small blue dot at
   their own start so the ring is never empty. Centered icon, label
   below, no percentage and no instruction text. Five ticks for a
   `0..4` range. Bezel ticks visible only while rotating (Samsung bezel); crown
   indicator highlighted only while rotating (crown). Progress is blue
   `#387AFF` in the normal range and orange `#E65B17` in the max zone (last
   two steps) on both ANC and Ambient; track is white 30%. Ticks:
   passed normal-zone ticks blue, max-zone (last two) passed ticks orange,
   current tick white, future ticks white 30%.
7. **Toggles** show their state on the knob (`20:22`/`20:23` etc.); off uses a
   neutral track with the knob on the left (not sampled in Figma).
8. **About.** Reachable from Device below Forget device, with
   `Based on BudBuddy by BenEgeDeniz` and `Licensed under GPLv3`; no implied
   endorsement. Not in Figma; added per prompt.
9. **App display name** is exactly `Galaxy buds`. The Figma New screen text
   says `Buds Manager`; the prompt's display-name rule wins and the screen
   title uses `Galaxy buds`.
---

## 4. Model capability rules (as implemented, tied to frames)

| Model | Slider stops | ANC levels | Ambient levels | Adaptive | Conversation | EQ presets | Level card |
|---|---|---|---|---|---|---|---|
| Buds FE (Frame 1 `1:2`) | Off / Ambient / ANC | none | none | no | no | no (capability table) | hidden |
| Buds3 FE (Frames 2/3) | Off / Ambient / ANC | 0..4 | 0..4 | no | no | yes | shown in ANC/Ambient |
| Buds3 Pro | Off / Ambient / ANC / Adaptive | 0..4 | 0..2 | yes | yes | yes | shown |
| Buds4 Pro | Off / Ambient / ANC / Adaptive | 0..4 | 0..4 | yes | yes | yes | shown |
| Unknown | Off / Ambient / ANC | none | none | no | no | no | hidden |

- **Buds FE conflict:** Frame 1 shows an Equalizer card, but
  `BudsCapabilities` says regular Buds FE has no EQ. Code capability wins; EQ
  is hidden. Also no Noise control level card in Frame 1, which matches.
- **Custom EQ** (`0x07`) exists but has no designed row. The shipped preset
  list is the six Figma rows; Custom is not rendered. Custom EQ UI remains an
  open question.
- **EQ preset bytes:** Normal `0`, Bass boost `1`, Soft/Smooth `2`,
  Dynamic `3`, Clear `4`, Treble boost `5`, Custom `7`. There is no `6`.
  EQ is fire-and-forget, no confirmation UI.
- **Buds3 Pro ambient `0..2`** does not match the five-tick frame. The level
  screen renders one tick per actual step (3 ticks for `0..2`) so the UI does
  not offer unsupported values.
---

## 5. Open questions and conservative choices

1. **Figma `Buds Manager` vs prompt `Galaxy buds`.** Chosen: app name and New
   screen title `Galaxy buds`, per the explicit display-name rule.
2. **Frame 1 EQ vs capability table.** Chosen: hide EQ on regular Buds FE,
   per prompt rule and existing `BudsCapabilities`.
3. **Off label.** No Figma frame shows the slider at Off. Chosen: `Off`.
4. **Adaptive stop.** No Figma frame. Chosen: a fourth evenly spaced slider
   stop only on models whose capability table allows Adaptive; label `Adaptive`.
5. **Arc color at max zone.** The prompt's rule wins over the sampled
   frames: orange is the max zone (last two steps) on both ANC and Ambient,
   never a mode color; the normal range is blue. Resolved: levels 3 and 4 of
   `0..4` are orange on either screen, and the same rule applies to the
   level-card ring.
6. **Charging lightning (`19:214`, `19:271`, `91:81`).** `BudsStatus` has no
   charging field. Chosen: no lightning/charging arc; all battery progress is
   white. **UNVERIFIED** on hardware until charging is parsed.
7. **More-settings initial state.** Figma shows all three toggles On, but
   `BudsStatus` does not parse one-earbud NC, sidetone/ambient-during-calls or
   in-ear-calls. Chosen: UI-local state defaults to On to match the frames,
   then flips and sends the command on tap. **UNVERIFIED** against the buds.
8. **Toggle-off appearance.** Not sampled. Chosen: `#2E2E2E` track with a
   white knob on the left.
9. **EQ initial selection.** Figma shows Normal selected; EQ is write-only and
   not reported by `0x61`. Chosen: no selection until the user persists/sets a
   preset; only the stored preset is highlighted.
10. **Rotary vs bezel detection.** No API distinguishes the two. Chosen:
    `Build.MANUFACTURER == Samsung` -> bezel ticks; otherwise crown indicator.
    A Samsung watch without a physical bezel will still get ticks. **UNVERIFIED**
    on hardware.
11. **Forget device with multiple saved devices.** Link map says New -
    Disconnected. Chosen: remove the active device; show New only when no
    devices remain, otherwise Saved - Disconnected for the next device.
    **UNVERIFIED** product decision.
12. **Conversation detection row.** Not in Figma. Chosen: show it as a fourth
    More-settings toggle only when the capability table allows it.
13. **About.** Not in Figma. Chosen: a capsule row below Forget device opening
    a small overlay with the required attribution text.
14. **Level-screen dismissal.** Figma only shows active/inactive. Chosen:
    back/edge swipe returns to the connected home; no auto-dismiss timer.
15. **Rotary step threshold.** No hardware-measured value. Chosen: accumulate
    rotary pixels and step per ~40 dp of travel, with haptic feedback on each
    step. **UNVERIFIED** on hardware.
16. **Five ticks for non-`0..4` ranges.** Chosen: one tick per supported step
    (e.g. 3 ticks for Buds3 Pro Ambient `0..2`) rather than a misleading five.
### Emulator verification notes (2026-12-13)

- Booted `Wear_OS_XL_Round` (480 x 480, 320 dpi, no Bluetooth adapter) and installed the debug APK. No physical watch was connected over ADB.
- Verified rendered states: New - Disconnected, Saved - Disconnected, Saved - Connecting,
  Saved - Failed (CouldNotReach variant), Saved - Change Device,
  Saved - Change Device - Connecting, connected home in ANC and Ambient,
  ANC and Ambient level screens, Equalizer, More settings, Device, About.
- Efficiency adaptation: the 14 sp `Active Noise cancelling mode` label wraps to
  two lines on the round display. Connection body text is 13.5 sp and picker
  device names are 15 sp so the Figma line breaks fit in the Roboto build.
- The AVD's OS status surface draws its own time chip above the app in addition
  to the app's curved clock. The app's `WindowInsets`/`FLAG_FULLSCREEN` setup did
  not suppress that chip on this image. On-watch system-bar behavior is still
  owed; the app's curved clock matches the Figma frame.