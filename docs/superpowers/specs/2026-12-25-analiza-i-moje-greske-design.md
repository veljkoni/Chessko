# Analiza koja objašnjava i „Moje greške" (izdanje 2.8)

Vlasnik je 2026-12-25 rekao: sledeći korak plana, što više može, bez objavljivanja. Grana `v2/analiza-koja-objasnjava`.
Obe platforme isto (iOS je uzor, Android 1:1), 8 jezika, bez interneta, bez AI teksta, bez novih zavisnosti.

## A. Zapis poteza na jeziku aplikacije (gotovo)
Čuva se sa srpskim slovima, prikazuje kroz `MoveNotation` (sr/de KDTLS, fr RDTFC, it RDTAC, ru Кр Ф Л С К, en/zh/hi
KQRBN). PGN uvek engleski. Dve iste figure na isto polje: `Sbd2`.

## B. Analiza koja objašnjava
- **Ekran analize dobija svoju tablu** (naslov, tačnost, tabla, objašnjenje, tabela). Dodir na potez u tabeli bira
  potez na toj tabli, svuda isto (Igra, korak, preko interneta); „Pogledaj na tabli" i `opensBoard` nestaju.
- **Greška** = `mistake` ili `blunder`. Strelice ‹ › idu kroz greške igrača (u igri u dvoje: obe strane), „Greška 2 od 5".
  Otvara se na najgoroj grešci igrača; bez greške na prelomnom potezu, inače na poslednjem potezu uz „Bez većih grešaka."
- Za grešku se crta pozicija PRE poteza i dve strelice: odigrano (`danger`) i bolje (`success`). Za ostale poteze
  pozicija posle poteza sa oznakom poslednjeg poteza.
- **Razlog** računa čista funkcija `MistakeExplainer` iz pozicije, odigranog poteza, boljeg poteza (motor, pozicija pre)
  i najboljeg odgovora (motor, pozicija posle). Redosled, prvi tačan pobeđuje:
  1. dozvoljen mat u N; 2. propušten mat u N; 3. odgovor uzima figuru i razmena donosi bar 200 cp: „bez odbrane" ako je
  niko ne brani, inače „nije dovoljno branjen"; 4. odgovor je viljuška; 5. bolji potez osvaja bar 200 cp uzimanjem;
  6. bolji potez je viljuška; 7. bez razloga: rečenica o pionima.
  Razmena (`exchange`) se računa legalnim uzimanjima najjeftinijom figurom, pa vezane figure i kralj rade tačno.
  Viljuška: figura napada bar dve mete (kralj, ili figura čije uzimanje donosi ≥ 200), a sama se ne može isplativo uzeti.
- Kad razlog nije siguran, prikazuje se samo bolji potez. Ništa se ne nagađa.

## C. Moje greške
- **Arhiva partija** (`archive.json`, najviše 200 partija; u istom fajlu su i greške): završene partije protiv računara, u dvoje i preko interneta. Ne ulaze
  koraci Puta i partije kraće od 5 poteza igrača. „Resetuj statistiku" je ne dira; partija se briše sa spiska.
- Kad se partija analizira, greške igrača (najviše 5 najgorih po partiji) ulaze na spisak sa pozicijom,
  boljim potezom, temom i rasporedom ponavljanja 1, 3, 7, 14, 30 dana. Promašaj vraća na 1 dan. Posle 30 je naučeno.
- **Vežba**: pozicija pre greške, „Ovde je odigrano X. Nađi bolje." Potez motora je tačan odmah; drugi potez proverava
  motor na dubini 12 i prima ga ako gubi manje od 50 cp.
- **Ulaz**: red „Moje greške" na tabu Zadaci (broj za danas). Ekran: broj za danas i „Vežbaj", najčešći razlog grešaka,
  spisak partija sa rezultatom; partija otvara analizu.
- U igri u dvoje se greške ne skupljaju (ne zna se čije su).

## Ne radimo sada
Protivnici nalik ljudima (Maia) i velike partije su sledeći koraci plana.
