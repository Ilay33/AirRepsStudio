# AirReps Studio native design tokens

The native Android visual blueprint is **AirReps-iOS v0.1.0**, release commit
`ac937d0cd7076ea47bfc0a361315ad4cc45d8fea`, specifically
`ios/AirRepsStudio/NativeUI.swift` and `ios/AirRepsStudio/Aura.swift`.
The Studio website and repository continue to define product features, flows,
and terminology; these tokens describe Android presentation only.

## Palette

| Token | Value | Use |
| --- | --- | --- |
| Canvas | `#080A0B` | Connected controls screen |
| Aura base | RGB `(0.045, 0.065, 0.07)` | Disconnected screen gradient base |
| Teal | `#18879B` | Brand accent and gradient |
| Coral | `#F84A32` | Brand gradient and low battery |
| Battery good | RGB `(0.16, 0.66, 0.42)` | Battery above 30% |
| Battery warning | RGB `(0.93, 0.62, 0.13)` | Battery at or below 30% |
| Card | white at 11.5% | Grouped preset/settings cards |
| Capsule | white at 17% | Selected segmented controls |
| Secondary text | white at 62% | Supporting descriptions |
| Heading text | white at 57% | Section labels |

## Type, spacing, and shapes

- iOS uses the system sans face. Compose uses the Android system sans face and
  keeps the same hierarchy: 28sp bold title, 17sp semibold primary action,
  15sp body, and 14sp notes.
- The mark is a 96pt rounded square in the reference. Android scales it to a
  phone-friendly 88dp rounded square with a waveform glyph; no upstream image
  or Apple product artwork is copied.
- Primary buttons are 50pt high pills in the reference; Android keeps at least
  50dp height and 48dp touch targets.
- Battery rings use a 46dp canvas with a 3dp stroke in Compose, matching the
  compact green indicators in the iOS Controls screenshot. Bud and case charge
  percentages sit directly below their respective rings.
- Cards and segmented controls use generous capsule rounding, thin translucent
  white outlines, and restrained glass-like fills over black.
- Bottom navigation is a floating rounded pill with Controls, EQ, Identity,
  and Advanced destinations.

## Screen treatment

- Disconnected: layered dark teal-to-coral aura over a deep teal base, a centered
  waveform mark, product title and short Bluetooth description, two concise
  safety/feature notes, a filled Connect earbuds pill, and an outlined Show all
  devices pill.
- Connected Controls: black canvas; the exact AirReps-iOS v0.1.0 Pro-style
  earbuds and case SVG assets (reused under GPL-3.0), rasterized for Android;
  buds sit left and case right with the iOS 104:181 dp artwork widths and
  battery rings below; a glassy Listening Mode selector; grouped EQ
  preset rows with check/waveform marks; Find My Buds; and the floating tab pill.
- Keep status and support claims tied to actual driver capabilities. Unsupported
  controls remain unavailable and must not send speculative protocol commands.
- Respect Android accessibility scaling, contrast, reduced motion, predictive
  back, and minimum touch targets.

## Product-reference tokens (not the current native palette)

`references/airreps-studio/src/index.css` at
`872b953fbfc76db5c73b30b204224bdcc3b018c2` was previously inspected. Its Geist
type, neutral surfaces, coral `#ec645d`, teal `#5ca9be`, chipset colors, and
desktop card rules remain useful for website parity, but do not override the
AirReps-iOS v0.1.0 native visual direction above.
