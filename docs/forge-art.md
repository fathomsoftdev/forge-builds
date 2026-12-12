# Forge opening artwork

The opening is rendered by native Android Canvas code in `ForgeIntroView`.
It combines a bundled transparent fire sprite with native iron grain, furnace
light, an anvil silhouette, drifting embers, metal lettering and smoke. Letter
fragments are sampled from the actual rendered words before they rise and fade.
No video, remote asset or audio is loaded.

## Fire asset

- File: `app/src/main/assets/art/forge-fire-v1.png`
- Generator: built-in image generation, transparent-background mode.
- Generated: 2026-11-30. The generated file is copied without raster edits.
- SHA-256: `5dcaf36754ff4a381f48e7b738d257570ca2cf20bea9be2be7d073334064dee9`
- Native decoding limits the longest edge to at most 1024 pixels. Mesh vertices,
  text fragments and a small smoke sprite are reused during animation.

Prompt used:

> Use case: stylized-concept. Asset type: a premium VFX flame sprite for a native Android blacksmith/forge opening animation, NOT a mockup or a whole screen. Generate ONE isolated, realistic, turbulent blacksmith forge fire plume on a genuinely transparent alpha background. Square 1024x1024 composition. A compact wide bed of glowing copper-orange fire near the lower center, with several naturally curling tongues of amber flame reaching upward, a small ivory-hot core, fine red embers and a few delicate translucent grey smoke wisps. Cinematic, physical flame detail, fierce but elegant, warm copper, ember red and pale gold, designed to look beautiful against almost-black iron. Keep the entire flame and tiny drifting embers inside the frame with generous transparent padding; center it and let the silhouette occupy about 65 percent width and 80 percent height. Soft natural translucent edges, no visible rectangular boundary, no drawn checkerboard. No text, lettering, watermark, person, anvil, weapon, border, UI, logo, ground plane, or opaque background. This will be layered below the separately rendered words FORGE YOUR FUTURE and gently warped by a native animation. Deliver the transparent image.

## Sequence and acceptance

Fire ignites first, then **FORGE YOUR FUTURE** appears and holds. The letters
break into rising ash while soft smoke passes through them. The overlay fades
away by 4.6 seconds; calculation startup happens independently underneath.
Tap anywhere to enter immediately. Disabled Android animations, restored
activities and incoming build imports bypass the sequence. Backgrounding the
activity ends it, so it does not replay on return.

Timing and launch-policy checks run in `ForgeIntroTimelineTest`. Native
animation, touch and frame-rate acceptance on an Android phone remain pending.
