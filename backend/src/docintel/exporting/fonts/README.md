# Bundled PNG fonts

Unmodified Noto Sans Regular/Bold **2.008**, official upstream
[notofonts/noto-fonts](https://github.com/notofonts/noto-fonts/tree/ffebf8c1ee449e544955a7e813c54f9b73848eac),
immutable commit `ffebf8c1ee449e544955a7e813c54f9b73848eac`.
Files are from `hinted/ttf/NotoSans/`; no runtime downloads or OS font fallback.
The upstream repository is archived; this pin intentionally identifies static
resources, not a claim to use the newest Noto release.

`OFL.txt` contains the upstream copyright and complete SIL Open Font License
1.1. Its redistribution condition allows bundling with software when the
copyright/license accompany the fonts. Fonts retain their original names/bytes;
do not sell the font files by themselves or imply endorsement. Generated PNGs
do not acquire the font license. Keep this notice/license with installed assets.

`manifest.json` records exact source URLs, versions and SHA-256 for each font and
the license. Unicode cmap coverage is compressed into inclusive integer ranges
(2,840 codepoints, 52 ranges for each style). It was derived from these exact
font bytes with build-only **fonttools4.61.1**; fontTools is not a runtime
dependency. Runtime checks font hashes before using the corresponding coverage,
then Pillow loads those exact bytes. Missing glyphs must fail rather than render
notdef boxes. Regular/bold coverage must both support all rendered characters.

Font files, license, manifest and notice live under the hatch wheel package tree.
Tests inspect wheel resources as well as source resources; installation must not
depend on the repository checkout or absolute file paths.
