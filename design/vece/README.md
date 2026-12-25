# Materijal za izgled „Veče"

- `icons.py`, `knight.py`: izvor crteža. `python3 design/vece/build_assets.py` pravi `ui.*` imagesete, `ic_ui_*` vektore,
  Android ikonu i `appicon-{light,dark,tinted}.svg`.
- PNG ikone (1024, bez providnosti) i `ic_launcher-playstore.png` (512) su rasterizovani iz tih SVG-ova u Chrome-u.
- Fontovi (`Chessko/Content/fonts`, `res/font`): Fraunces (opsz 36, wght 430, SOFT 0, WONK 0) i Literata (opsz 36, wght 430),
  zamrznuti fontTools-om i svedeni na latinicu odnosno latinicu i ćirilicu. Licenca SIL OFL 1.1 (`OFL-*.txt`).
