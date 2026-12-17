# Resource inventory

Every image and icon in this app, where it came from, and its license. The goal stated in the
project's constraints: no Paymaster 9.5 artwork or proprietary assets, reimplemented independently.

## Icons — Tabler Icons

205 category/account icons plus 31 UI icons (menus, toolbar actions, chevrons) are
[Tabler Icons](https://tabler.io/icons) v3.59.0, MIT licensed. The license text ships in
`app/src/main/res/raw/tabler_license.txt` and is shown on the Settings > About screen.

- Source SVGs: `@tabler/icons` npm package (not vendored; fetched at generation time, see below).
- Converted to Android `VectorDrawable`s at 1.5dp stroke width (Tabler's default is 2dp; this app's
  line art reads thinner at small sizes) by `tools/icons/generate_icons.py`.
- Output: `app/src/main/res/drawable/tb_*.xml` (236 files), `app/src/main/res/raw/tabler_license.txt`,
  and the generated lookup table `app/src/main/java/com/alifinance/paymaster/core/ui/PmIconCatalog.kt`.
- Regenerating: `npm pack @tabler/icons@3.59.0 && tar xzf tabler-icons-3.59.0.tgz`, then
  `python3 tools/icons/generate_icons.py <unpacked>/package`. Safe to re-run; it replaces its own
  output files.

What was and wasn't reused from Paymaster 9.5: only the *names* of Paymaster's icon keys
(`IC_BANK_CARD_1`, `IC_KEYBORD_CAR`, …), because those are the strings a Paymaster backup stores
against a category or account — keeping the names lets an imported choice still resolve to
*something* sensible. None of Paymaster's actual icon artwork was extracted, decompiled, or copied;
each key was hand-matched to the closest-meaning Tabler icon. See `RESOURCE_MAPPING.md` for the
full key-by-key mapping.

## Backgrounds — generated, not extracted

24 full-window background images (`app/src/main/res/drawable-nodpi/pm_bg_*.webp`, 1080x1920, plus a
120x214 thumbnail each) across the Settings background picker. Every pixel is drawn by
`tools/backgrounds/generate_backgrounds.py` (gradients, vignettes, and a few procedural patterns for
the "waves"/"motion" themes) — none is a screenshot, crop, or re-export of a Paymaster asset.

The only thing taken from Paymaster 9.5's own theme set is a handful of **sampled average colours**
per theme (5 hex values each, see `PALETTES` in the script), so the app can offer the same 24 colour
moods a Paymaster user would recognize, without containing any of Paymaster's images. Regenerating:
`pip install numpy opencv-python-headless && python3 tools/backgrounds/generate_backgrounds.py`.

## Everything else

All other drawables, layouts, and strings in this app were written from scratch for this project
(see `docs/UI_REDESIGN.md`) and are original work, not derived from Paymaster assets.

## Licenses

| Asset | License | Attribution location |
|---|---|---|
| Tabler Icons | MIT | `app/src/main/res/raw/tabler_license.txt`, shown in Settings > About |
| Generated backgrounds | Original work (this project) | — |
| App code | Original work (this project) | — |
