# AirReps Studio design tokens

Extracted from `references/airreps-studio/src/index.css` at commit `872b953fbfc76db5c73b30b204224bdcc3b018c2`.

## Color

| Token | Value |
| --- | --- |
| Canvas | `#151515` |
| Surface | `#1c1c1c` |
| Raised | `#232323` |
| Well | `#121212` |
| Ink | `#f3f2ef` |
| Ink secondary | `#a8a7a3` |
| Ink muted | `#7c7b77` |
| Coral / action | `#ec645d` / hover `#d94a41` |
| Teal | `#5ca9be` |
| Success / warning / error | `#5fcf8f` / `#f0b44c` / `#f2555a` |
| TigerBuilder | `#f5b942` |
| Huilian | `#4ea1ff` |
| HR | `#5ca9be` |
| Bluetrum | `#8b5cf6` |
| Brand gradient | `120deg, #5ca9be → #ec645d` |

## Typography and shape

- Geist sans; Geist Mono for technical values and code.
- Eyebrows: 11sp, medium, uppercase, 0.09em tracking.
- Cards: 20px radius, subtle 7% white border, inset highlight and low black shadow.
- Wells: 14px radius; inputs: 11px; buttons: 12px (14px for large buttons).
- Standard button height 38px; large 48px; icon button 32px.
- Canvas has soft teal glow upper-left and coral glow upper-right.

## Native adaptation

Keep Android touch targets at least 48dp even where the desktop reference uses smaller controls. Use the extracted dark neutral surfaces, coral primary action, teal secondary accent, understated borders and chipset-specific status colors. No AirReps logo or product imagery is reused.
