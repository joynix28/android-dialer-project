---
name: liquid-dialer-ui
description: Look and interaction rules of the Téléphone app (liquid glass, keypad, ringing screen, lists, colours, large text, landscape). Use when creating or changing any Compose screen, component, icon or animation in ui/.
---

# Interface

An original design. No layout, icon, sound or drawing taken from Xiaomi, Apple, Google or Samsung. What makes it ours: one colour per person, sound rings, white cards on a soft background, green for calls, glass only where something floats.

## Glass (`ui/theme/Glass.kt`)

- Real lens on Android 13 and later: an AGSL shader bends, splits and lights what is behind. Android 12: blur. Older, or switched off: opaque, with `solid`.
- `Modifier.glassSource(state)` marks what is seen through; it must never contain the glass. Put an opaque `background` right after it.
- **Glass does not look through glass.** Group neighbours in one panel and use plain translucent circles inside (`FlatRound`, `Control`).
- Use it for the bottom bar, the docked keypad, call buttons and chips. Never for list rows, forms or long text.
- Text on glass over an unknown picture needs a veil: keep `GlassLevel.veil`, or pass a stronger one. The call photo has its own gradients in `CallBackdrop`.
- Creating the shader can fail on odd graphics stacks: `Lens.create()` returns null and the blur takes over.

## Calls

- Name first, large, at the top. The bottom third belongs to the thumb.
- Answering takes a slide across the whole width. Decline, message, reminder and assistant are 60 dp circles with a name, apart from the slider. With TalkBack, plain buttons replace the slider.
- The rings move only while somebody waits. A long call must not redraw the screen.
- Red is only for ending or refusing, green only for calling or answering.

## Keypad

- Docked under the list, pulled up to the whole screen, or beside the list in landscape. `KeypadState.rise` goes from 0 to 1 and drives every size.
- Digits use `tnum`. Haptic feedback on press. Keys stay left to right in every language.

## Everywhere

- Touch targets of 48 dp at least. Labels of icons in `stringResource`. Colour is never the only sign.
- Test with 200 % text, in Arabic, in landscape, on 720 x 1280 and on a tablet: `tools/device/run.py` takes these pictures.
- White text on colour: 4.5:1 for small text (`Palette.readable`).
- Rows of a lazy list that look like one card: `CardItem(first, last)`.
- Settings: one coloured tile per subject, the same colour everywhere (`Hue`). A new setting also goes in the search index of `MoreTab.kt`.
- Texts: plain verbs, sentence case, no jargon. French uses "vous". Seven languages, always all of them.
