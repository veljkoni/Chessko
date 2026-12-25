# Izgled „Veče" (Chessko 2.7): dizajn

Status: **odobreno 2026-12-25** (pravac A); polica sa figurama iz pravca B ide na Put.
Slike: `chessko-dizajn-snimci/pravci-chessko-3/izabran-A/` (nisu u git-u), izvor u `izvor/s2.py`.

## Zašto i šta je uspeh

Aplikacija se zove „Elegant Chess", a izgleda kao podrazumevana iOS aplikacija: mnogo kartica, traka tabova prekriva
listu poteza, ništa ne podseća na sajt. Uspeh: sajt, prodavnica i aplikacija deluju kao jedna celina, tabla je najveća
stvar na ekranu i ništa je ne prekriva.

**Nije cilj:** nove funkcije („Moje greške", savet, bolji potez, likovi protivnika) idu u 2.8 i kasnije. Pravila igre,
motor, server, format sačuvanih partija i kurikulum se ne menjaju. 6 tema table i 5 stilova figura ostaju.

## Pristupi

1. **Ceo novi izgled u jednom izdanju, iOS i Android zajedno (predlog).** Korisnik nikad ne vidi pola starog i pola novog.
2. Ekran po ekran kroz više izdanja: manji rizik, ali mesecima mešan izgled.
3. Samo boje i font preko postojećeg rasporeda: najjeftinije, ali ostaju kartice i prekrivena lista, dakle glavni problem.

## Boje

| Token | Svetla | Tamna |
|---|---|---|
| ground | `#EDF0F6` | `#0B1022` |
| surface | `#FFFFFF` | `#151C34` |
| fill | `#E1E6F0` | `#1E2740` |
| line | `#D6DCE8` | `#232C46` |
| ink | `#121A33` | `#EEF1F7` |
| inkMuted | `#5E6780` | `#8B93A7` |
| accent / onAccent | `#2E4A8A` / `#FFFFFF` | `#8FAEF0` / `#0B1022` |
| success | `#28704A` | `#6FCF97` |
| warning | `#865F21` | `#E0B252` |
| danger | `#B3261E` | `#F2857A` |

Svi tekstualni parovi nad ground/surface/fill su izračunati i ≥ 4,5:1 (`success` je zato tamniji nego danas).
`ContrastTest` dobija nove vrednosti; stari izuzetak `success/fill` nestaje.

**Tema table „Klasična"** menja polja: svetla `#E4E9F3`/`#7E8FB8`, tamna `#B9C3DB`/`#5A6C9A`. Ovo je prva tema koja prati
svetlu/tamnu temu; ostalih pet ostaje isto u obe. **Stil figura „Staklene"** postaje podrazumevan za onoga ko stil nije
menjao; sačuvan izbor se poštuje. Oznaka poslednjeg poteza: `#E0B252` 55 %.

## Slova

- **Fraunces** (težina oko 420) za naslove, imena, velike brojeve i cifre sata; sistemski font za ostalo. Licenca OFL,
  font se ugrađuje u obe aplikacije.
- Fraunces nema ćirilicu, kineski ni devanagari: ruski naslovi idu u Literati, kineski u sistemski serif, hindi u sistemski
  serif ako postoji, inače u sistemski font. Isto pravilo kao na sajtu.
- Skala: ekran 33, sekcija 22–25, brojevi 26–40, telo 15–16,5, sitno 13. Sve prati veličinu teksta iz sistema.
- Potezi ostaju u sistemskom fontu sa tabularnim ciframa.

## Zajednička pravila

- Bez kartica osim za jednu izdvojenu stvar po ekranu (trenutno poglavlje na Putu). Razdvajaju razmak i tanka linija.
- Tabla na telefonu u portretu ide **od ivice do ivice**: `BoardSizing` prestaje da oduzima 2 × 16 (`GameView`, `PuzzleView`,
  koraci, lekcija, igra preko interneta; iOS i Android, uz testove tabele). Tablet i pejzaž ostaju po istom računu.
- Traka tabova je puna, bez providnosti, i sadržaj se završava iznad nje.
- Dugmad: glavno je kapsula u `accent`, sporedno kapsula u `surface`. Najmanja visina dodira 44 pt / 48 dp.
- Jedan nacrtan set ikonica (mreža 24, linija 1,5, zaobljeni krajevi) zamenjuje SF simbole i Material ikone na ovim ekranima,
  isti crteži na obe platforme. Ikone unutar teksta lekcija ostaju kakve jesu.

## Ekrani

1. **Igra:** red sa „+" i podešavanjima; protivnik i težina (dodir otvara izbor težine kao danas); tabla; „Ti si na potezu" sa
   poslednjim potezom protivnika; jedan red poteza sa strelicama za pregled umesto dva bloka; Vrati, Predaj, Više. Dodir na red
   otvara celu listu. Uzete figure i sat (igra preko interneta) stoje u redu igrača.
2. **Zadaci:** datum sa strelicama, naslov je tema zadatka, ko je na potezu, tabla, težina i rejting, „Prikaži rešenje".
   Kad za temu nema naslova: „Pronađi najbolji potez".
3. **Put:** tamna scena u obe teme sa šest figura na podu koji ih odražava: pešak = Osnove, skakač = Notacija, lovac = Otvaranje,
   top = Taktika, dama = Središnjica, kralj = Završnica. Završeno poglavlje je osvetljena figura, trenutno ima topao sjaj, ostale su
   siluete. Ispod je lista poglavlja, trenutno je otvoreno sa koracima. Dnevni cilj ostaje, u redu ispod naslova. Tekst je rodno
   neutralan („2 od 6 figura").
4. **Lekcija:** serifni naslovi, telo 16,5, tabla cele širine, bez kutija oko pasusa. Kutije pravila ostaju.
5. **Analiza:** dva velika procenta, prelomni potez sa „Pogledaj na tabli", tabela poteza sa oznakama (★ ! ✓ ?! ? ??). Račun se ne menja.
6. **Podešavanja:** iste grupe i isti redosled kao danas; tabla i figure kao red pločica.
7. **Igra preko interneta:** kod kao najveći tekst, pozivanje ispod. Tok i poruke isti.
8. **Sat:** polovine ostaju crna i bela, cifre u Fraunces-u sa tabularnim ciframa; traka ista.
9. **Koraci Puta, promocija, kraj partije, dijalozi:** ista pravila; nema posebnih crteža.
10. **iPad / tablet:** tabla levo, panel desno sa punom listom poteza. Tabovi levo na Androidu od 840 dp (kao danas); na iPad-u ostaje
    sistemski položaj trake, pa se slika iPad-a tu razlikuje od izvedbe.

## Ikona

Ikona A: skakač sa svetlom sa leve strane na tamnoplavom, sa odrazom. iOS dobija svetlu, tamnu i jednobojnu varijantu, Android
prilagodljivu i jednobojnu ikonu. Isti znak u prodavnicama i na sajtu (favicon) u istom izdanju.

## Provera

Testovi kontrasta, veličine table i rečnika na obe platforme; snimci svih ekrana u obe teme na telefonu i tabletu na sr, de, ru i hi
(najduži tekstovi i zamenska slova), poređeni sa slikama; najveća veličina teksta iz sistema na Igri i Putu.

## Rizici

- Klasična tabla menja izgled ljudima koji su navikli na staru.
- Na najmanjim telefonima tabla cele širine ostavlja manje mesta ispod; red poteza tada ostaje jedan, a akcije ne smeju ispasti sa ekrana.
- Izmena dira oko 20 ekrana na dve platforme: radi se na zasebnoj grani i izlazi tek kad je cela gotova.
