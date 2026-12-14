# KAnime logo

The [transparent Frosted Glass master](kanime-glass.png) supplies the artwork for the launcher, Android startup icon, welcome step and navigation rail. Android loads a [288 px foreground](../app/src/main/res/drawable-xxxhdpi/kanime_glass.png). It occupies 72 dp inside the 108 dp adaptive layer. Legacy launchers use the same artwork with a rounded or circular gradient background.

- [512 × 512 PNG](kanime-512.png) shows the square, full-color icon.
- [Launcher preview](launcher-preview.png) shows the mark with circular and rounded-square masks.
- The [original vector](../app/src/main/res/drawable/kanime_mark.xml) remains the monochrome layer. The facial cutouts preserve the wink when Android applies a single tint. The [SVG](kanime.svg) contains the same paths.

## Frosted Glass artwork

The built-in image generation tool used the previous 512 px launcher artwork as a reference and this prompt.

```text
Use case: logo-brand
Asset type: KAnime app logo, single transparent foreground for a mobile launcher.
Edit the supplied KAnime monogram into a polished frosted glass emblem. Keep the exact recognizable outline and proportions of this thick uppercase K with a winking anime cat in the left upright, the two swept pointed arms and one floating four-point sparkle at the right. Keep the large happy cat face, navy ink eye, wink, tiny mouth and whiskers. Replace the ivory material with luminous opaque milky ice glass, with subtle inner cyan and periwinkle refractions, a broad soft white sheen and a crisp polished bevel catching studio highlights on the edges. Color the star a bright glacial turquoise. Tasteful, simple, front-on, high contrast, readable at 48px against deep midnight blue. No extra symbols, additional stars, text, cast shadow, halo, tile, framing, surface or background. Give the K a solid bright interior. The background must be completely transparent including between the K and the star. Square canvas, entire design centered with clear margins.
```

## Original artwork

The [original PNG](kanime.png) was created with the built-in image generation tool using the following prompt.

```text
Use case: logo-brand
Asset type: KAnime Android app launcher logo, single square master artwork.
Create an original, striking, clever monogram for an anime streaming app. A big, bold, immediately readable uppercase K whose left upright doubles as a charming minimalist anime cat, with two pointed ear tips and a tiny confident winking face carved into the thick stem. The right arms of the K sweep powerfully out like two tapered strokes of manga ink. Nest one small warm apricot four-point anime sparkle in the open space to the right of the K's joint. The cat and the K should be one inseparable, memorable silhouette. Playful, precise, sophisticated Japanese graphic design. Draw custom letterforms, with confident optical curves and carefully controlled negative space, legible at 48 pixels.
Flat vector style, very few shapes, solid warm ivory mark and one apricot accent on solid deep espresso brown (#2A1915) extending to every edge. Center the compact nearly square symbol optically, filling about 68% of canvas width and height with balanced margins. No lettering besides the K itself, no wordmark, no frame, no tile outline or rounded canvas corners, no mockup, no gradients, no grain, no lighting or shadows, no watermark.
```
