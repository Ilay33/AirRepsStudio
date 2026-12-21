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

## Liquid Glass treatment

- Shared glass fill: `#202124` at 54% opacity, with a 16dp soft shadow,
  1dp white edge at 16%, and a second inner edge at 7%.
- The floating tab bar sits 24dp above the navigation inset, with a diffused
  teal halo offset 5dp below its capsule to make the control visibly hover.
- Specular sheen: white at 10.5% at the upper rim, fading through a 7% inner
  glow to transparent; a restrained dark lower tint adds depth.
- Selected tab and listening-mode pills use a translucent teal, violet, coral,
  and warm-white edge tint. Their position follows a Compose spring
  (`dampingRatio .76`, `stiffness 360` for tabs; `.74`, `390` for modes).
- API 31+ applies Compose/Android `RenderEffect` blur to the soft tint and
  atmospheric layers. Compose's public blur modifier does not sample arbitrary
  sibling pixels as a true backdrop blur; the glass surfaces therefore use
  translucent fills and specular layers for a stable appearance on all
  supported Android versions. The expensive blur remains limited to decorative
  layers behind the floating controls and screen aura.
- The connected top tool capsule, mode selector, grouped cards, buttons, and
  floating tab bar share these fill, edge, sheen, and shadow tokens. Text and
  icons remain opaque for contrast, and interactive targets stay at least
  48dp high.

## Screen treatment

- Disconnected: layered dark reddish-brown-to-teal aura, top-right globe action,
  centered rounded-square teal-to-coral waveform mark, the supplied AirReps
  Studio title and Bluetooth LE subtitle, two safety/feature notes, filled
  Connect earbuds and darker teal Show all devices pills, and the floating
  four-tab bar with Controls selected.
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
