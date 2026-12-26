#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
build_localizations.py — generates Chessko/Localizable.xcstrings (String Catalog).

Source language: Serbian (sr). The Serbian text used in code (Text("…"),
String(localized:"…"), LocalizedStringKey(…)) IS the catalog key. This script
emits translations for: en, fr, de, it, ru, zh-Hans, hi.

Run:  python3 build_localizations.py
Any UI string present in code but missing here simply falls back to Serbian.

Od Faze 3 katalog pokriva SAMO interfejs. Tekst lekcija zivi u
Chessko/Content/lessons/<lekcija>.<jezik>.json i generise ga
build_lesson_json.py — ne dodavati sadrzaj lekcija ovde.
"""
import json, os

LANGS = ["en", "fr", "de", "it", "ru", "zh-Hans", "hi"]
OUT = os.path.join(os.path.dirname(__file__), "Chessko", "Localizable.xcstrings")

# key = Serbian source string ; value = {lang: translation}
T = {}

def add(sr, en, fr, de, it, ru, zh, hi):
    T[sr] = {"en": en, "fr": fr, "de": de, "it": it, "ru": ru, "zh-Hans": zh, "hi": hi}

# Množine (dizajnerski pregled, spec § 3). Kategorija se bira u kodu
# (`PluralRules`, `Chessko/Logic/LocalFormat.swift`), a svaka kategorija je
# običan ključ `<osnova>#one|few|many|other`. Jezik bez neke kategorije dobija
# vrednost svoje `other` forme, pa svaki ključ ima svih 8 jezika.
PLURAL_CATS = ["one", "few", "many", "other"]

def add_plural(base, forms):
    for c in PLURAL_CATS:
        vals = {l: f.get(c, f["other"]) for l, f in forms.items()}
        add(f"{base}#{c}", vals["en"], vals["fr"], vals["de"], vals["it"], vals["ru"], vals["zh-Hans"], vals["hi"])
        T[f"{base}#{c}"]["__sr"] = vals["sr"]

# ── Piece names (PieceType.srbName / value table / piece rows) ───────────────
add("Kralj", "King", "Roi", "König", "Re", "Король", "国王", "राजा")
add("Dama", "Queen", "Dame", "Dame", "Donna", "Ферзь", "皇后", "वज़ीर")
add("Top", "Rook", "Tour", "Turm", "Torre", "Ладья", "车", "हाथी")
add("Lovac", "Bishop", "Fou", "Läufer", "Alfiere", "Слон", "象", "ऊँट")
add("Skakač", "Knight", "Cavalier", "Springer", "Cavallo", "Конь", "马", "घोड़ा")
add("Pešak", "Pawn", "Pion", "Bauer", "Pedone", "Пешка", "兵", "प्यादा")

# ── Colour adjectives (a11y, lowercase) ─────────────────────────────────────
add("beli", "white", "blanc", "weiß", "bianco", "белый", "白方", "सफ़ेद")
add("crni", "black", "noir", "schwarz", "nero", "чёрный", "黑方", "काला")

# (Colour-picker buttons reuse the localized adjective, capitalised in code,
#  so no separate "Beli"/"Crni" keys — avoids String Catalog symbol collisions.)

# ── Accessibility ───────────────────────────────────────────────────────────
add("mogući potez", "legal move", "coup possible", "möglicher Zug", "mossa possibile", "возможный ход", "可走位置", "संभावित चाल")
add("prazno", "empty", "vide", "leer", "vuoto", "пусто", "空", "खाली")
add("izabrano", "selected", "sélectionné", "ausgewählt", "selezionato", "выбрано", "已选中", "चयनित")
add("poslednji potez", "last move", "dernier coup", "letzter Zug", "ultima mossa", "последний ход", "上一步", "पिछली चाल")
add("Dupli dodir za potez", "Double-tap to move", "Toucher deux fois pour jouer", "Doppeltippen zum Ziehen", "Tocca due volte per muovere", "Двойное касание, чтобы сходить", "双击移动", "चलने के लिए दो बार टैप करें")
add("Dupli dodir za izbor", "Double-tap to select", "Toucher deux fois pour sélectionner", "Doppeltippen zum Auswählen", "Tocca due volte per selezionare", "Двойное касание для выбора", "双击选择", "चुनने के लिए दो बार टैप करें")

# ── Tabs ────────────────────────────────────────────────────────────────────
add("Igra", "Play", "Jouer", "Spielen", "Gioca", "Игра", "对弈", "खेल")
add("Zadaci", "Puzzles", "Problèmes", "Aufgaben", "Problemi", "Задачи", "谜题", "पहेलियाँ")
add("Učenje", "Learn", "Apprendre", "Lernen", "Impara", "Обучение", "学习", "सीखें")

# ── Game screen chrome ──────────────────────────────────────────────────────
add("Nova igra", "New game", "Nouvelle partie", "Neues Spiel", "Nuova partita", "Новая игра", "新对局", "नया खेल")
add("Napustiti partiju?", "Leave the game?", "Quitter la partie ?", "Spiel verlassen?", "Abbandonare la partita?", "Покинуть партию?", "离开对局？", "खेल छोड़ें?")
add("Napusti", "Leave", "Quitter", "Verlassen", "Abbandona", "Покинуть", "离开", "छोड़ें")
add("Nastavi", "Continue", "Continuer", "Fortsetzen", "Continua", "Продолжить", "继续", "जारी रखें")
add("Partija je u toku. Sigurno želiš da počneš iznova?",
    "A game is in progress. Are you sure you want to start over?",
    "Une partie est en cours. Voulez-vous vraiment recommencer ?",
    "Ein Spiel läuft. Möchtest du wirklich neu beginnen?",
    "Una partita è in corso. Vuoi davvero ricominciare?",
    "Партия в процессе. Точно начать заново?",
    "对局正在进行中。确定要重新开始吗？",
    "एक खेल चल रहा है। क्या आप वाकई फिर से शुरू करना चाहते हैं?")
add("Izaberi stranu", "Choose a side", "Choisir un camp", "Wähle eine Seite", "Scegli il colore", "Выберите сторону", "选择执棋方", "अपना पक्ष चुनें")
add("Izaberi figuru", "Choose a piece", "Choisir une pièce", "Wähle eine Figur", "Scegli un pezzo", "Выберите фигуру", "选择棋子", "मोहरा चुनें")
add("Stockfish zahteva NNUE fajlove", "Stockfish requires NNUE files", "Stockfish nécessite des fichiers NNUE", "Stockfish benötigt NNUE-Dateien", "Stockfish richiede file NNUE", "Stockfish требует файлы NNUE", "Stockfish 需要 NNUE 文件", "Stockfish के लिए NNUE फ़ाइलें आवश्यक हैं")
add("Ti", "You", "Vous", "Du", "Tu", "Вы", "你", "आप")

# ── Stringovi koji su ranije ostali bez kljuca (Faza 3.1) ────────────────────
# Nadjeni kontrolnom proverom "svaki Loc() ima kljuc". Bez njih `Loc(_:)` vraca
# sam kljuc, pa je korisnik na svih 7 stranih jezika video srpski tekst — i to
# na objavama koje se vide u SVAKOJ partiji (sah, mat).
# "Beli"/"Crni" NISU ovde: kljucevi "beli"/"crni" postoje, a generisanje simbola
# im pravi isti simbol pa build puca. GameView zato koristi `.capitalized`.
add("Šah! Beli kralj je napadnut.", "Check! The white king is under attack.", "Échec ! Le roi blanc est attaqué.", "Schach! Der weiße König wird angegriffen.", "Scacco! Il re bianco è sotto attacco.", "Шах! Белый король под боем.", "将军！白王受到攻击。", "शह! सफ़ेद राजा पर हमला है।")
add("Šah! Crni kralj je napadnut.", "Check! The black king is under attack.", "Échec ! Le roi noir est attaqué.", "Schach! Der schwarze König wird angegriffen.", "Scacco! Il re nero è sotto attacco.", "Шах! Чёрный король под боем.", "将军！黑王受到攻击。", "शह! काले राजा पर हमला है।")
add("Predati partiju?", "Resign the game?", "Abandonner la partie ?", "Partie aufgeben?", "Abbandonare la partita?", "Сдать партию?", "认输？", "बाज़ी छोड़ें?")
add("Potvrda", "Confirm", "Confirmer", "Bestätigen", "Conferma", "Подтвердить", "确认", "पुष्टि करें")
add("Resetuj", "Reset", "Réinitialiser", "Zurücksetzen", "Reimposta", "Сбросить", "重置", "रीसेट करें")
add("Zatvori", "Close", "Fermer", "Schließen", "Chiudi", "Закрыть", "关闭", "बंद करें")
add("Klasični", "Classic", "Classiques", "Klassisch", "Classici", "Классические", "经典", "क्लासिक")

# ── Difficulty (GameDifficulty.label) ───────────────────────────────────────
add("Lak", "Easy", "Facile", "Leicht", "Facile", "Лёгкий", "简单", "आसान")
add("Srednji", "Medium", "Moyen", "Mittel", "Medio", "Средний", "中等", "मध्यम")
add("Težak", "Hard", "Difficile", "Schwer", "Difficile", "Сложный", "困难", "कठिन")

# ── Game status messages ────────────────────────────────────────────────────
add("Tvoj potez", "Your move", "À vous de jouer", "Du bist am Zug", "Tocca a te", "Ваш ход", "轮到你了", "आपकी चाल")
add("Prijatelj je na potezu", "Your friend’s move", "Au tour de ton ami", "Dein Freund ist am Zug", "Tocca al tuo amico", "Ход друга", "轮到朋友了", "दोस्त की चाल")
add("Šah! Tvoj kralj je napadnut.", "Check! Your king is under attack.", "Échec ! Votre roi est attaqué.", "Schach! Dein König wird angegriffen.", "Scacco! Il tuo re è sotto attacco.", "Шах! Ваш король под атакой.", "将军！你的国王被攻击。", "शह! आपके राजा पर हमला है।")
add("Šah! Napadaš kralja.", "Check! You attack the king.", "Échec ! Vous attaquez le roi.", "Schach! Du greifst den König an.", "Scacco! Attacchi il re.", "Шах! Вы атакуете короля.", "将军！你在攻击对方国王。", "शह! आप राजा पर हमला कर रहे हैं।")
add("Pat – remi!", "Stalemate – draw!", "Pat – nulle !", "Patt – remis!", "Stallo – patta!", "Пат – ничья!", "逼和——平局！", "गतिरोध – ड्रॉ!")
add("Remi – pravilo 50 poteza.", "Draw – fifty-move rule.", "Nulle – règle des 50 coups.", "Remis – 50-Züge-Regel.", "Patta – regola delle 50 mosse.", "Ничья – правило 50 ходов.", "平局——50回合规则。", "ड्रॉ – पचास-चाल नियम।")
add("Remi – ponavljanje pozicije.", "Draw – repetition.", "Nulle – répétition.", "Remis – Stellungswiederholung.", "Patta – ripetizione.", "Ничья – повторение позиции.", "平局——重复局面。", "ड्रॉ – पुनरावृत्ति।")
add("Remi – nedovoljan materijal.", "Draw – insufficient material.", "Nulle – matériel insuffisant.", "Remis – ungenügendes Material.", "Patta – materiale insufficiente.", "Ничья – недостаточно материала.", "平局——子力不足。", "ड्रॉ – अपर्याप्त सामग्री।")
add("Remi – dogovor.", "Draw – by agreement.", "Nulle – par accord.", "Remis – durch Einigung.", "Patta – per accordo.", "Ничья – по соглашению.", "平局——双方同意。", "ड्रॉ – आपसी सहमति।")

# ── Igra preko interneta (iOS Task 10) ──────────────────────────────────────
# Ponovo korišćeni ključevi (nisu dupliran): Otkaži, Zatvori, Predaj, Nastavi,
# Predati partiju?, Analiziraj partiju, Ti, Na potezu, Na potezu si!,
# Remi – dogovor., Prijatelj je na potezu.
add("Igraj preko interneta", "Play over the internet", "Jouer en ligne", "Online spielen", "Gioca online", "Играть по интернету", "在线对弈", "इंटरनेट पर खेलें")
add("Tvoj kod", "Your code", "Ton code", "Dein Code", "Il tuo codice", "Твой код", "你的代码", "तुम्हारा कोड")
add("Kopiraj", "Copy", "Copier", "Kopieren", "Copia", "Копировать", "复制", "कॉपी करें")
add("Podeli kod", "Share code", "Partager le code", "Code teilen", "Condividi il codice", "Поделиться кодом", "分享代码", "कोड साझा करें")
add("Novi kod", "New code", "Nouveau code", "Neuer Code", "Nuovo codice", "Новый код", "新代码", "नया कोड")
add("Kod prijatelja", "Friend’s code", "Code de ton ami", "Code deines Freundes", "Codice del tuo amico", "Код друга", "朋友的代码", "दोस्त का कोड")
add("Pozovi prijatelja", "Invite a friend", "Inviter un ami", "Freund einladen", "Invita un amico", "Пригласить друга", "邀请朋友", "दोस्त को बुलाओ")
add("Pozovi", "Invite", "Inviter", "Einladen", "Invita", "Пригласить", "邀请", "बुलाओ")
add("Čekam da prijatelj prihvati…", "Waiting for your friend to accept…", "J’attends que ton ami accepte…", "Warte, bis dein Freund annimmt…", "Aspetto che il tuo amico accetti…", "Жду, пока друг примет приглашение…", "等待朋友接受…", "दोस्त के स्वीकार करने का इंतज़ार है…")
add("Kod %@ te poziva na partiju", "Code %@ invites you to a game", "Le code %@ t’invite à une partie", "Code %@ lädt dich zu einer Partie ein", "Il codice %@ ti invita a una partita", "Код %@ приглашает тебя на партию", "代码 %@ 邀请你对弈", "कोड %@ तुम्हें बाज़ी के लिए बुला रहा है")
add("Prihvati", "Accept", "Accepter", "Annehmen", "Accetta", "Принять", "接受", "स्वीकार करें")
add("Odbij", "Decline", "Refuser", "Ablehnen", "Rifiuta", "Отклонить", "拒绝", "अस्वीकार करें")
add("Prijatelj je odbio poziv.", "Your friend declined the invite.", "Ton ami a refusé l’invitation.", "Dein Freund hat die Einladung abgelehnt.", "Il tuo amico ha rifiutato l’invito.", "Друг отклонил приглашение.", "朋友拒绝了邀请。", "दोस्त ने बुलावा अस्वीकार कर दिया।")
add("Prijatelj trenutno nije dostupan. Neka otvori „Igraj preko interneta“.", "Your friend isn’t available right now. Ask them to open “Play over the internet”.", "Ton ami n’est pas disponible pour le moment. Demande-lui d’ouvrir « Jouer en ligne ».", "Dein Freund ist gerade nicht erreichbar. Er soll „Online spielen“ öffnen.", "Il tuo amico non è disponibile al momento. Digli di aprire «Gioca online».", "Друг сейчас недоступен. Пусть откроет «Играть по интернету».", "朋友目前不在线。请让对方打开“在线对弈”。", "दोस्त अभी उपलब्ध नहीं है। उससे कहो कि “इंटरनेट पर खेलें” खोले।")
add("Prijatelj je već u partiji.", "Your friend is already in a game.", "Ton ami est déjà en partie.", "Dein Freund spielt schon eine Partie.", "Il tuo amico è già in una partita.", "Друг уже в партии.", "朋友已经在对局中。", "दोस्त पहले से बाज़ी में है।")
add("To je tvoj kod.", "That’s your own code.", "C’est ton propre code.", "Das ist dein eigener Code.", "Questo è il tuo codice.", "Это твой код.", "这是你自己的代码。", "यह तुम्हारा ही कोड है।")
add("Previše poziva, pokušaj za minut.", "Too many invites, try again in a minute.", "Trop d’invitations, réessaie dans une minute.", "Zu viele Einladungen, versuch es in einer Minute erneut.", "Troppi inviti, riprova tra un minuto.", "Слишком много приглашений, попробуй через минуту.", "邀请太频繁，请一分钟后再试。", "बहुत ज़्यादा बुलावे, एक मिनट बाद कोशिश करो।")
add("Neispravan kod.", "Invalid code.", "Code invalide.", "Ungültiger Code.", "Codice non valido.", "Неверный код.", "代码无效。", "कोड गलत है।")
add("Za igru preko interneta potrebna je novija verzija aplikacije.", "Playing over the internet requires a newer version of the app.", "Le jeu en ligne nécessite une version plus récente de l’application.", "Für das Spielen über das Internet ist eine neuere Version der App nötig.", "Per giocare online serve una versione più recente dell’app.", "Для игры по интернету нужна более новая версия приложения.", "在线对弈需要更新版本的应用。", "इंटरनेट पर खेलने के लिए ऐप का नया संस्करण चाहिए।")
add("Poziv je otkazan.", "The invite was cancelled.", "L’invitation a été annulée.", "Die Einladung wurde zurückgezogen.", "L’invito è stato annullato.", "Приглашение отменено.", "邀请已取消。", "बुलावा रद्द कर दिया गया।")
add("Nema veze sa internetom.", "No internet connection.", "Pas de connexion internet.", "Keine Internetverbindung.", "Nessuna connessione a internet.", "Нет подключения к интернету.", "没有网络连接。", "इंटरनेट कनेक्शन नहीं है।")
add("Povezujem…", "Connecting…", "Connexion…", "Verbinde…", "Mi collego…", "Подключаюсь…", "正在连接…", "कनेक्ट हो रहा है…")
add("Prijatelj je izgubio vezu, čekam…", "Your friend lost connection, waiting…", "Ton ami a perdu la connexion, j’attends…", "Dein Freund hat die Verbindung verloren, ich warte…", "Il tuo amico ha perso la connessione, aspetto…", "У друга пропала связь, жду…", "朋友断线了，等待中…", "दोस्त का कनेक्शन टूट गया, इंतज़ार है…")
add("Ponovo se povezujem…", "Reconnecting…", "Reconnexion…", "Verbinde erneut…", "Mi ricollego…", "Подключаюсь снова…", "正在重新连接…", "फिर से कनेक्ट हो रहा है…")
add("Ponudi remi", "Offer a draw", "Proposer nulle", "Remis anbieten", "Offri patta", "Предложить ничью", "提议和棋", "ड्रॉ का प्रस्ताव दो")
add("Prijatelj nudi remi.", "Your friend offers a draw.", "Ton ami propose nulle.", "Dein Freund bietet Remis an.", "Il tuo amico offre patta.", "Друг предлагает ничью.", "朋友提议和棋。", "दोस्त ड्रॉ का प्रस्ताव दे रहा है।")
add("Prijatelj je odbio remi.", "Your friend declined the draw.", "Ton ami a refusé la nulle.", "Dein Freund hat Remis abgelehnt.", "Il tuo amico ha rifiutato la patta.", "Друг отказался от ничьей.", "朋友拒绝了和棋。", "दोस्त ने ड्रॉ अस्वीकार कर दिया।")
add("Partija je prekinuta.", "The game was aborted.", "La partie a été interrompue.", "Die Partie wurde abgebrochen.", "La partita è stata interrotta.", "Партия прервана.", "对局已中断。", "बाज़ी रोक दी गई।")
add("Prijatelj", "Friend", "Ami", "Freund", "Amico", "Друг", "朋友", "दोस्त")
add("Partija će te čekati.", "The game will wait for you.", "La partie t’attendra.", "Die Partie wartet auf dich.", "La partita ti aspetterà.", "Партия подождёт тебя.", "对局会等你回来。", "बाज़ी तुम्हारा इंतज़ार करेगी।")
add("Sat i dalje teče.", "The clock keeps running.", "La pendule continue de tourner.", "Die Uhr läuft weiter.", "L’orologio continua a correre.", "Часы продолжают идти.", "棋钟会继续走。", "घड़ी चलती रहेगी।")
# ── Partija na vreme (iOS Task 7) ───────────────────────────────────────────
add("Vreme", "Time", "Temps", "Zeit", "Tempo", "Время", "时间", "समय")
add("Bez sata", "No clock", "Sans pendule", "Ohne Uhr", "Senza orologio", "Без часов", "不计时", "बिना घड़ी")
add("Partija: %@", "Game: %@", "Partie : %@", "Partie: %@", "Partita: %@", "Партия: %@", "对局：%@", "बाज़ी: %@")
add("Odigraj prvi potez: %@", "Make your first move: %@", "Joue ton premier coup : %@", "Mach deinen ersten Zug: %@", "Fai la tua prima mossa: %@", "Сделай первый ход: %@", "请走第一步：%@", "पहली चाल चलो: %@")
add("Isteklo ti je vreme.", "Your time ran out.", "Ton temps est écoulé.", "Deine Zeit ist abgelaufen.", "Il tuo tempo è scaduto.", "У тебя закончилось время.", "你的时间用完了。", "तुम्हारा समय खत्म हो गया।")
add("Prijatelju je isteklo vreme.", "Your friend’s time ran out.", "Le temps de ton ami est écoulé.", "Die Zeit deines Freundes ist abgelaufen.", "Il tempo del tuo amico è scaduto.", "У друга закончилось время.", "朋友的时间用完了。", "दोस्त का समय खत्म हो गया।")
add("Partija je prekinuta jer prvi potez nije odigran.", "The game was aborted because the first move wasn’t played.", "La partie a été interrompue car le premier coup n’a pas été joué.", "Die Partie wurde abgebrochen, weil der erste Zug nicht gespielt wurde.", "La partita è stata interrotta perché la prima mossa non è stata giocata.", "Партия прервана, потому что первый ход не был сделан.", "对局已中止，因为没有走第一步。", "पहली चाल न चली जाने के कारण बाज़ी रोक दी गई।")
add("Prijatelj treba da ažurira aplikaciju za igru na vreme.", "Your friend needs to update the app to play with a clock.", "Ton ami doit mettre à jour l’application pour jouer avec une pendule.", "Dein Freund muss die App aktualisieren, um mit Uhr zu spielen.", "Il tuo amico deve aggiornare l’app per giocare con l’orologio.", "Другу нужно обновить приложение, чтобы играть на время.", "朋友需要更新应用才能计时对弈。", "दोस्त को समय के साथ खेलने के लिए ऐप अपडेट करना होगा।")

# ── Puzzle screen ───────────────────────────────────────────────────────────
add("Izaberi dan", "Choose a day", "Choisir un jour", "Tag wählen", "Scegli un giorno", "Выберите день", "选择日期", "दिन चुनें")
add("Otkaži", "Cancel", "Annuler", "Abbrechen", "Annulla", "Отмена", "取消", "रद्द करें")
add("Otvori", "Open", "Ouvrir", "Öffnen", "Apri", "Открыть", "打开", "खोलें")
add("Rešeni zadaci", "Solved puzzles", "Problèmes résolus", "Gelöste Aufgaben", "Problemi risolti", "Решённые задачи", "已解决的谜题", "हल की गई पहेलियाँ")
add("Danas", "Today", "Aujourd’hui", "Heute", "Oggi", "Сегодня", "今天", "आज")
add("Juče", "Yesterday", "Hier", "Gestern", "Ieri", "Вчера", "昨天", "कल")
add("Učitavam zadatak...", "Loading puzzle…", "Chargement du problème…", "Aufgabe wird geladen…", "Caricamento problema…", "Загрузка задачи…", "正在加载谜题…", "पहेली लोड हो रही है…")
add("Greška pri učitavanju.", "Loading error.", "Erreur de chargement.", "Ladefehler.", "Errore di caricamento.", "Ошибка загрузки.", "加载出错。", "लोडिंग त्रुटि।")
add("Pronađi pravi potez za bele", "Find the right move for White", "Trouvez le bon coup pour les Blancs", "Finde den richtigen Zug für Weiß", "Trova la mossa giusta per il Bianco", "Найдите верный ход за белых", "为白方找到正确的一步", "सफ़ेद के लिए सही चाल खोजें")
add("Pronađi pravi potez za crne", "Find the right move for Black", "Trouvez le bon coup pour les Noirs", "Finde den richtigen Zug für Schwarz", "Trova la mossa giusta per il Nero", "Найдите верный ход за чёрных", "为黑方找到正确的一步", "काले के लिए सही चाल खोजें")
add("Pogrešno. Pokušaj ponovo.", "Wrong. Try again.", "Faux. Réessayez.", "Falsch. Versuch es nochmal.", "Sbagliato. Riprova.", "Неверно. Попробуйте снова.", "错误。再试一次。", "गलत। फिर कोशिश करें।")
add("Odlično! Zadatak rešen!", "Excellent! Puzzle solved!", "Excellent ! Problème résolu !", "Ausgezeichnet! Aufgabe gelöst!", "Ottimo! Problema risolto!", "Отлично! Задача решена!", "太棒了！谜题已解决！", "बढ़िया! पहेली हल हो गई!")
add("Rešenje...", "Solution…", "Solution…", "Lösung…", "Soluzione…", "Решение…", "解答…", "समाधान…")
add("Prikaži rešenje", "Show solution", "Voir la solution", "Lösung anzeigen", "Mostra soluzione", "Показать решение", "显示解答", "समाधान दिखाएँ")
add("Sledeći dan", "Next day", "Jour suivant", "Nächster Tag", "Giorno successivo", "Следующий день", "下一天", "अगला दिन")
add("Sledeći zadatak", "Next puzzle", "Problème suivant", "Nächste Aufgabe", "Prossimo problema", "Следующая задача", "下一题", "अगली पहेली")
add("Zadatak za danas je rešen!", "Today’s puzzle is solved!", "Le problème du jour est résolu !", "Die heutige Aufgabe ist gelöst!", "Il problema di oggi è risolto!", "Задача на сегодня решена!", "今天的谜题已完成！", "आज की पहेली हल हो गई!")
add("Pokušaj ponovo", "Try again", "Réessayer", "Erneut versuchen", "Riprova", "Попробовать снова", "重试", "फिर कोशिश करें")
add("Nema dostupnih zadataka", "No puzzles available", "Aucun problème disponible", "Keine Aufgaben verfügbar", "Nessun problema disponibile", "Нет доступных задач", "暂无可用谜题", "कोई पहेली उपलब्ध नहीं")
add("Zadatak je oštećen", "This puzzle is corrupted", "Ce problème est corrompu", "Diese Aufgabe ist beschädigt", "Questo problema è danneggiato", "Задача повреждена", "该题目已损坏", "यह पहेली क्षतिग्रस्त है")
add("Neispravan FEN", "Invalid FEN", "FEN invalide", "Ungültiges FEN", "FEN non valido", "Неверный FEN", "无效的 FEN", "अमान्य FEN")
add("Baza zadataka nije dostupna", "Puzzle database unavailable", "Base de problèmes indisponible", "Aufgabendatenbank nicht verfügbar", "Database dei problemi non disponibile", "База задач недоступна", "题目数据库不可用", "पहेली डेटाबेस उपलब्ध नहीं")

# ── Puzzle themes ───────────────────────────────────────────────────────────
# ── Izgled Veče: Zadaci i koraci ──
add("Mat u jednom potezu", "Mate in one", "Mat en un coup", "Matt in einem Zug", "Matto in una mossa", "Мат в один ход", "一步将杀", "एक चाल में मात")
add("Mat u dva poteza", "Mate in two", "Mat en deux coups", "Matt in zwei Zügen", "Matto in due mosse", "Мат в два хода", "两步将杀", "दो चालों में मात")
add("Mat u tri poteza", "Mate in three", "Mat en trois coups", "Matt in drei Zügen", "Matto in tre mosse", "Мат в три хода", "三步将杀", "तीन चालों में मात")
add("Mat u četiri poteza", "Mate in four", "Mat en quatre coups", "Matt in vier Zügen", "Matto in quattro mosse", "Мат в четыре хода", "四步将杀", "चार चालों में मात")
add("Mat u pet poteza", "Mate in five", "Mat en cinq coups", "Matt in fünf Zügen", "Matto in cinque mosse", "Мат в пять ходов", "五步将杀", "पाँच चालों में मात")
add("Pronađi najbolji potez", "Find the best move", "Trouve le meilleur coup", "Finde den besten Zug", "Trova la mossa migliore", "Найди лучший ход", "找出最佳着法", "सबसे अच्छी चाल खोजो")
add("Tvoj rejting", "Your rating", "Ton classement", "Deine Wertung", "Il tuo punteggio", "Твой рейтинг", "你的等级分", "तुम्हारी रेटिंग")
add("Težina, %@", "Difficulty, %@", "Difficulté, %@", "Schwierigkeit, %@", "Difficoltà, %@", "Сложность, %@", "难度，%@", "कठिनाई, %@")
add("Vrati potez", "Undo move", "Annuler le coup", "Zug zurücknehmen", "Annulla mossa", "Отменить ход", "撤销一步", "चाल पूर्ववत करें")
add("Predaj partiju", "Resign the game", "Abandonner la partie", "Partie aufgeben", "Abbandona la partita", "Сдать партию", "认输", "खेल में हार मानें")
add("Mat", "Mate", "Mat", "Matt", "Matto", "Мат", "将杀", "मात")
add("Viljuška", "Fork", "Fourchette", "Gabel", "Forchetta", "Вилка", "双叫", "कांटा")
add("Vezivanje", "Pin", "Clouage", "Fesselung", "Inchiodatura", "Связка", "牵制", "पिन")
add("Probod", "Skewer", "Enfilade", "Spieß", "Infilata", "Сквозной удар", "串击", "स्क्यूअर")
add("Žrtva", "Sacrifice", "Sacrifice", "Opfer", "Sacrificio", "Жертва", "弃子", "बलिदान")
add("Otkriveni napad", "Discovered attack", "Attaque à la découverte", "Abzugsangriff", "Attacco di scoperta", "Вскрытое нападение", "闪击", "खुला हमला")
add("Odvlačenje", "Deflection", "Déviation", "Ablenkung", "Deviazione", "Отвлечение", "引离", "विचलन")
add("Odbrana", "Defence", "Défense", "Verteidigung", "Difesa", "Защита", "防守", "बचाव")
add("Napad na damu", "Queenside attack", "Attaque à l’aile dame", "Damenflügelangriff", "Attacco sull’ala di donna", "Атака на ферзевом фланге", "后翼进攻", "वज़ीर-पक्ष हमला")
add("Napad na kralja", "Kingside attack", "Attaque à l’aile roi", "Königsflügelangriff", "Attacco sull’ala di re", "Атака на королевском фланге", "王翼进攻", "राजा-पक्ष हमला")

# ── ChessPuzzle.difficultyLabel ─────────────────────────────────────────────
add("Lako", "Easy", "Facile", "Leicht", "Facile", "Легко", "简单", "आसान")
add("Srednje", "Medium", "Moyen", "Mittel", "Medio", "Средне", "中等", "मध्यम")
add("Teško", "Hard", "Difficile", "Schwer", "Difficile", "Сложно", "困难", "कठिन")

# ── Learn tab home ──────────────────────────────────────────────────────────
add("Nauči šah", "Learn chess", "Apprendre les échecs", "Schach lernen", "Impara gli scacchi", "Учитесь играть в шахматы", "学习国际象棋", "शतरंज सीखें")

# ── Learn scenarios / move count ────────────────────────────────────────────
add("Rokada", "Castling", "Roque", "Rochade", "Arrocco", "Рокировка", "王车易位", "कैसलिंग")
add("Promocija", "Promotion", "Promotion", "Umwandlung", "Promozione", "Превращение", "升变", "प्रमोशन")
add("Nema mogućih poteza", "No legal moves", "Aucun coup possible", "Keine möglichen Züge", "Nessuna mossa possibile", "Нет возможных ходов", "无可走的棋", "कोई संभव चाल नहीं")

# ── Mate-exercise (Lesson 1) status ─────────────────────────────────────────
add("Bravo! Mat! 🎉", "Bravo! Checkmate! 🎉", "Bravo ! Échec et mat ! 🎉", "Bravo! Schachmatt! 🎉", "Bravo! Scacco matto! 🎉", "Браво! Мат! 🎉", "太棒了！将死！🎉", "शाबाश! शहमात! 🎉")
add("Poraz — pokušaj ponovo.", "Defeat — try again.", "Défaite — réessayez.", "Niederlage — versuch es nochmal.", "Sconfitta — riprova.", "Поражение — попробуйте снова.", "失败——再试一次。", "हार — फिर कोशिश करें।")
add("Remi — pazi na pat! Pokušaj ponovo.", "Draw — watch for stalemate! Try again.", "Nulle — attention au pat ! Réessayez.", "Remis — Vorsicht vor Patt! Versuch es nochmal.", "Patta — attento allo stallo! Riprova.", "Ничья — берегитесь пата! Попробуйте снова.", "平局——小心逼和！再试一次。", "ड्रॉ — गतिरोध से बचें! फिर कोशिश करें।")
add("Šah! Nastavi...", "Check! Keep going…", "Échec ! Continuez…", "Schach! Mach weiter…", "Scacco! Continua…", "Шах! Продолжайте…", "将军！继续…", "शह! जारी रखें…")
add("Šah — mora da se braniš!", "Check — you must defend!", "Échec — vous devez défendre !", "Schach — du musst verteidigen!", "Scacco — devi difenderti!", "Шах — нужно защищаться!", "将军——你必须应将！", "शह — आपको बचाव करना होगा!")
add("Crni razmišlja...", "Black is thinking…", "Les Noirs réfléchissent…", "Schwarz denkt nach…", "Il Nero sta pensando…", "Чёрные думают…", "黑方思考中…", "काला सोच रहा है…")
add("Na potezu si!", "Your move!", "À vous de jouer !", "Du bist am Zug!", "Tocca a te!", "Ваш ход!", "轮到你了！", "आपकी चाल!")

# ── Opening / mate exercise (lesson cards) ──────────────────────────────────
add("Potez %lld — pronađi pravi potez za bele!", "Move %lld — find the right move for White!", "Coup %lld — trouvez le bon coup pour les Blancs !", "Zug %lld — finde den richtigen Zug für Weiß!", "Mossa %lld — trova la mossa giusta per il Bianco!", "Ход %lld — найдите верный ход за белых!", "第 %lld 步——为白方找到正确的一步！", "चाल %lld — सफ़ेद के लिए सही चाल खोजें!")
add("Bravo! Otvaranje savladano! ✓", "Bravo! Opening mastered! ✓", "Bravo ! Ouverture maîtrisée ! ✓", "Bravo! Eröffnung gemeistert! ✓", "Bravo! Apertura padroneggiata! ✓", "Браво! Дебют освоен! ✓", "太棒了！开局已掌握！✓", "शाबाश! ओपनिंग में महारत! ✓")
add("Pogrešan potez — pokušaj ponovo.", "Wrong move — try again.", "Mauvais coup — réessayez.", "Falscher Zug — versuch es nochmal.", "Mossa sbagliata — riprova.", "Неверный ход — попробуйте снова.", "走错了——再试一次。", "गलत चाल — फिर कोशिश करें।")
add("Sjajno! Mat pronađen! 🏆", "Great! Mate found! 🏆", "Génial ! Mat trouvé ! 🏆", "Großartig! Matt gefunden! 🏆", "Ottimo! Matto trovato! 🏆", "Отлично! Мат найден! 🏆", "太棒了！找到将杀！🏆", "बढ़िया! मात मिल गई! 🏆")
add("Nije to — traži pravi ključni potez!", "Not quite — look for the key move!", "Pas tout à fait — cherchez le coup clé !", "Nicht ganz — suche den Schlüsselzug!", "Non proprio — cerca la mossa chiave!", "Не то — ищите ключевой ход!", "不对——寻找关键的一步！", "वह नहीं — मुख्य चाल खोजें!")
add("Pronađi mat u 1 potezu!", "Find mate in 1!", "Trouvez le mat en 1 !", "Finde Matt in 1!", "Trova il matto in 1!", "Найдите мат в 1 ход!", "找出一步杀！", "1 चाल में मात खोजें!")
add("Pronađi ključni potez!", "Find the key move!", "Trouvez le coup clé !", "Finde den Schlüsselzug!", "Trova la mossa chiave!", "Найдите ключевой ход!", "找出关键的一步！", "मुख्य चाल खोजें!")

# ── Generic lesson UI ───────────────────────────────────────────────────────
add("Ponovo", "Restart", "Recommencer", "Neu", "Ricomincia", "Заново", "重来", "फिर से")
add("Mat u %lld", "Mate in %lld", "Mat en %lld", "Matt in %lld", "Matto in %lld", "Мат в %lld", "%lld 步杀", "%lld में मात")
add("Lekcija nije dostupna", "Lesson unavailable", "Leçon indisponible", "Lektion nicht verfügbar", "Lezione non disponibile", "Урок недоступен", "课程不可用", "पाठ उपलब्ध नहीं")

# ── Piece explorer (Lekcija 1, `LessonPieceExplorer`) ───────────────────────
add("Specijalna pravila", "Special rules", "Règles spéciales", "Spezielle Regeln", "Regole speciali", "Особые правила", "特殊规则", "विशेष नियम")
add("— izaberi i istraži na tabli", "— pick one and explore on the board", "— choisissez et explorez sur l’échiquier", "— wähle aus und erkunde auf dem Brett", "— scegli ed esplora sulla scacchiera", "— выберите и изучите на доске", "——选择并在棋盘上探索", "— चुनें और बोर्ड पर जानें")
add("Tapni figuru da je promeniš · Tapni polje da je premestiš", "Tap a piece to change it · Tap a square to move it", "Touchez une pièce pour la changer · Touchez une case pour la déplacer", "Tippe auf eine Figur, um sie zu wechseln · Tippe auf ein Feld, um sie zu versetzen", "Tocca un pezzo per cambiarlo · Tocca una casa per spostarlo", "Коснитесь фигуры, чтобы сменить · Коснитесь поля, чтобы переместить", "点按棋子可更换 · 点按格子可移动", "मोहरा बदलने के लिए टैप करें · खाने पर टैप कर इसे हिलाएँ")

# ── Piece value table: point words ──────────────────────────────────────────
# NE brisati: `L_PieceValueTable` ih SASTAVLJA interpolacijom ("\(value) bod…"),
# pa ih pretraga literala po Swift izvoru ne vidi i prijavi kao nekorišćene.
add("1 bod", "1 point", "1 point", "1 Punkt", "1 punto", "1 очко", "1 分", "1 अंक")
add("3 boda", "3 points", "3 points", "3 Punkte", "3 punti", "3 очка", "3 分", "3 अंक")
add("5 boda", "5 points", "5 points", "5 Punkte", "5 punti", "5 очков", "5 分", "5 अंक")
add("9 bodova", "9 points", "9 points", "9 Punkte", "9 punti", "9 очков", "9 分", "9 अंक")

# ── Chess clock + statistics ────────────────────────────────────────────────
add("90 minuta za celu partiju uz dodavanje od 30 sekundi po potezu (format domaćih liga).", "90 minutes for the entire game with a 30-second increment per move (national league format).", "90 minutes pour toute la partie avec un incrément de 30 secondes par coup (format ligue nationale).", "90 Minuten für die gesamte Partie mit 30 Sekunden Inkrement pro Zug (Format der nationalen Liga).", "90 minuti per l'intera partita con incremento di 30 secondi per mossa (formato lega nazionale).", "90 минут на всю партию с добавлением 30 секунд на ход (формат национальной лиги).", "整场比赛 90 分钟，每步增加 30 秒（国家联赛格式）。", "पूरे खेल के लिए 90 मिनट और प्रति चाल 30 सेकंड की वृद्धि (राष्ट्रीय लीग प्रारूप)।")
add("Statistika igranja", "Game Statistics", "Statistiques de jeu", "Spielstatistiken", "Statistiche di gioco", "Статистика игры", "游戏统计", "खेल सांख्यिकी")
add("Odigrano", "Played", "Jouées", "Gespielt", "Giocate", "Сыграно", "已玩", "खेला गया")
add("Pobede", "Wins", "Victoires", "Siege", "Vittorie", "Победы", "获胜", "जीत")
add("Porazi", "Losses", "Défaites", "Niederlagen", "Sconfitte", "Поражения", "失利", "हार")
add("Remi", "Draws", "Nulles", "Remis", "Patte", "Ничьи", "平局", "ड्रॉ")
add("Uspešnost", "Win Rate", "Taux de victoire", "Siegesrate", "Percentuale di vittorie", "Процент побед", "胜率", "जीत दर")
add("Najbolji niz", "Best Streak", "Meilleure série", "Beste Serie", "Miglior serie", "Лучшая серия", "最佳连胜", "सर्वश्रेष्ठ सिलसिला")
add("Rešeno zadataka", "Puzzles Solved", "Problèmes résolus", "Gelöste Rätsel", "Problemi risolti", "Решено задач", "已解谜题", "हल की गई पहेलियाँ")
add("Rejting zadataka", "Puzzle rating", "Classement des problèmes", "Aufgaben-Wertung", "Punteggio problemi", "Рейтинг задач", "谜题评分", "पहेली रेटिंग")
add("Resetuj statistiku", "Reset Statistics", "Réinitialiser les statistiques", "Statistiken zurücksetzen", "Reimposta statistiche", "Сбросить статистику", "重置统计", "सांख्यिकी रीसेट करें")
add("Da li želiš da resetuješ celu statistiku?", "Do you want to reset all statistics?", "Veux-tu réinitialiser toutes les statistiques ?", "Möchtest du alle Statistiken zurücksetzen?", "Vuoi reimpostare tutte le statistiche?", "Сбросить всю статистику?", "要重置所有统计数据吗？", "सभी सांख्यिकी रीसेट करें?")

# ── LearnViewModel.infoText (piece-explorer descriptions) ────────────────────
add("Kreće se jedno polje napred. Uzima figuru dijagonalno ispred sebe. Sa startne pozicije može da skoči i dva polja odjednom.",
    "It moves one square forward. It captures a piece diagonally in front of it. From its starting position it may jump two squares at once.",
    "Il avance d’une case. Il capture une pièce en diagonale devant lui. Depuis sa case de départ, il peut avancer de deux cases d’un coup.",
    "Er zieht ein Feld vorwärts. Er schlägt eine Figur diagonal vor sich. Von seinem Startfeld darf er zwei Felder auf einmal vorrücken.",
    "Avanza di una casa. Cattura un pezzo in diagonale davanti a sé. Dalla posizione iniziale può saltare due case in una volta.",
    "Ходит на одно поле вперёд. Бьёт фигуру по диагонали перед собой. С начальной позиции может пойти сразу на два поля.",
    "向前走一格。斜前方吃子。从起始位置可一次跳两格。",
    "यह एक खाना आगे चलता है। अपने सामने तिरछे मोहरा मारता है। शुरुआती स्थिति से एक बार में दो खाने कूद सकता है।")
add("Kreće se horizontalno ili vertikalno, koliko god polja želi. Ne može preskakati figure.",
    "It moves horizontally or vertically, as many squares as it likes. It cannot jump over pieces.",
    "Elle se déplace horizontalement ou verticalement, autant de cases qu’elle veut. Elle ne peut pas sauter par-dessus les pièces.",
    "Er zieht waagerecht oder senkrecht, beliebig weit. Er kann keine Figuren überspringen.",
    "Si muove in orizzontale o verticale, per quante case vuole. Non può saltare i pezzi.",
    "Ходит по горизонтали или вертикали на любое число полей. Не может перепрыгивать фигуры.",
    "横向或纵向走任意格数。不能跳过棋子。",
    "यह क्षैतिज या लंबवत, जितने चाहे खाने चलता है। यह मोहरों के ऊपर से नहीं कूद सकता।")
add("Kreće se u obliku slova L: dva polja u jednom pravcu pa jedno bočno. Jedina figura koja može preskočiti druge.",
    "It moves in an L shape: two squares in one direction, then one to the side. The only piece that can jump over others.",
    "Il se déplace en forme de L : deux cases dans une direction puis une sur le côté. La seule pièce qui peut sauter par-dessus les autres.",
    "Er zieht in L-Form: zwei Felder in eine Richtung, dann eins zur Seite. Die einzige Figur, die über andere springen kann.",
    "Si muove a forma di L: due case in una direzione poi una di lato. L’unico pezzo che può saltare gli altri.",
    "Ходит буквой «Г»: два поля в одну сторону, затем одно вбок. Единственная фигура, способная перепрыгивать через другие.",
    "走 L 形：朝一个方向走两格，再横走一格。唯一能跳过其他棋子的棋子。",
    "यह L आकार में चलता है: एक दिशा में दो खाने फिर एक बगल में। एकमात्र मोहरा जो दूसरों के ऊपर से कूद सकता है।")
add("Kreće se dijagonalno, koliko god polja želi. Uvek ostaje na istoj boji polja.",
    "It moves diagonally, as many squares as it likes. It always stays on the same colour of square.",
    "Il se déplace en diagonale, autant de cases qu’il veut. Il reste toujours sur la même couleur de case.",
    "Er zieht diagonal, beliebig weit. Er bleibt immer auf der gleichen Feldfarbe.",
    "Si muove in diagonale, per quante case vuole. Resta sempre sullo stesso colore di casa.",
    "Ходит по диагонали на любое число полей. Всегда остаётся на полях одного цвета.",
    "沿对角线走任意格数。始终停留在同色格上。",
    "यह तिरछे, जितने चाहे खाने चलता है। यह हमेशा एक ही रंग के खाने पर रहता है।")
add("Najjača figura na tabli. Kombinuje kretanje topa i lovca — horizontalno, vertikalno i dijagonalno.",
    "The strongest piece on the board. It combines the rook’s and bishop’s movement — horizontal, vertical and diagonal.",
    "La pièce la plus forte de l’échiquier. Elle combine les déplacements de la tour et du fou — horizontal, vertical et diagonal.",
    "Die stärkste Figur auf dem Brett. Sie verbindet die Bewegung von Turm und Läufer — waagerecht, senkrecht und diagonal.",
    "Il pezzo più forte della scacchiera. Combina il movimento di torre e alfiere — orizzontale, verticale e diagonale.",
    "Сильнейшая фигура на доске. Сочетает ход ладьи и слона — по горизонтали, вертикали и диагонали.",
    "棋盘上最强的棋子。它兼具车和象的走法——横、竖、斜皆可。",
    "बोर्ड का सबसे मजबूत मोहरा। यह हाथी और ऊँट की चाल को मिलाता है — क्षैतिज, लंबवत और तिरछा।")
add("Kreće se jedno polje u bilo kom smeru. Ne sme stati na polje koje napada protivnik. Zaštiti ga!",
    "It moves one square in any direction. It must not move to a square attacked by the opponent. Protect it!",
    "Il se déplace d’une case dans n’importe quelle direction. Il ne doit pas aller sur une case attaquée par l’adversaire. Protégez-le !",
    "Er zieht ein Feld in beliebige Richtung. Er darf nicht auf ein vom Gegner angegriffenes Feld ziehen. Beschütze ihn!",
    "Si muove di una casa in qualsiasi direzione. Non può andare su una casa attaccata dall’avversario. Proteggilo!",
    "Ходит на одно поле в любом направлении. Нельзя вставать на поле, атакованное соперником. Защищайте его!",
    "向任意方向走一格。不能走到对手攻击的格子上。保护好它！",
    "यह किसी भी दिशा में एक खाना चलता है। यह विरोधी द्वारा हमलाग्रस्त खाने पर नहीं जा सकता। इसकी रक्षा करें!")
add("Poseban potez: ako kralj i top nisu se još pomerali i između njih nema figura, kralj skoči dva polja ka topu, a top preskoči kralja. Tapni g1 (kratka rokada) ili c1 (duga rokada).",
    "A special move: if the king and rook have not yet moved and there are no pieces between them, the king jumps two squares toward the rook and the rook hops over the king. Tap g1 (kingside) or c1 (queenside).",
    "Un coup spécial : si le roi et la tour n’ont pas encore bougé et qu’aucune pièce ne les sépare, le roi saute de deux cases vers la tour et la tour franchit le roi. Touchez g1 (petit roque) ou c1 (grand roque).",
    "Ein besonderer Zug: Wenn König und Turm noch nicht gezogen haben und keine Figur dazwischen steht, springt der König zwei Felder zum Turm und der Turm überspringt den König. Tippe g1 (kurze Rochade) oder c1 (lange Rochade).",
    "Una mossa speciale: se re e torre non si sono ancora mossi e non ci sono pezzi tra loro, il re salta due case verso la torre e la torre scavalca il re. Tocca g1 (arrocco corto) o c1 (arrocco lungo).",
    "Особый ход: если король и ладья ещё не ходили и между ними нет фигур, король прыгает на два поля к ладье, а ладья перескакивает через короля. Коснитесь g1 (короткая рокировка) или c1 (длинная).",
    "特殊走法：如果王和车都还未移动且它们之间没有棋子，王朝车跳两格，车越过王。点按 g1（短易位）或 c1（长易位）。",
    "विशेष चाल: यदि राजा और हाथी अभी तक नहीं हिले हैं और उनके बीच कोई मोहरा नहीं है, तो राजा हाथी की ओर दो खाने कूदता है और हाथी राजा के ऊपर से कूदता है। g1 (छोटी कैसलिंग) या c1 (बड़ी कैसलिंग) पर टैप करें।")
add("Posebno uzimanje pešakom: ako protivnički pešak skoči dva polja i nađe se pored tvojeg pešaka, možeš ga uzeti 'u prolazu' — kao da se pomerio samo jedno polje. Tapni d6.",
    "A special pawn capture: if an enemy pawn jumps two squares and lands beside your pawn, you may take it 'en passant' — as if it had moved only one square. Tap d6.",
    "Une prise spéciale du pion : si un pion adverse avance de deux cases et se retrouve à côté de votre pion, vous pouvez le prendre « en passant » — comme s’il n’avait avancé que d’une case. Touchez d6.",
    "Ein besonderer Bauernschlag: Springt ein gegnerischer Bauer zwei Felder vor und landet neben deinem Bauern, darfst du ihn „en passant“ schlagen — als wäre er nur ein Feld gezogen. Tippe d6.",
    "Una cattura speciale del pedone: se un pedone avversario salta di due case e si trova accanto al tuo, puoi prenderlo 'en passant' — come se avesse mosso di una sola casa. Tocca d6.",
    "Особое взятие пешкой: если пешка соперника прыгает на два поля и оказывается рядом с вашей, вы можете взять её «на проходе» — как если бы она пошла на одно поле. Коснитесь d6.",
    "特殊的兵吃法：如果对方的兵跳两格并停在你的兵旁边，你可以「吃过路兵」——就像它只走了一格一样。点按 d6。",
    "प्यादे का विशेष मारना: यदि विरोधी प्यादा दो खाने कूदकर आपके प्यादे के बगल में आ जाए, तो आप उसे 'अन पासां' (चलते-चलते) मार सकते हैं — मानो वह केवल एक खाना चला हो। d6 पर टैप करें।")
add("Kad beli pešak stigne do osmog reda (redovi 8), može se pretvoriti u bilo koju figuru — gotovo uvek u damu. Tapni e8.",
    "When a white pawn reaches the eighth rank (row 8) it can turn into any piece — almost always a queen. Tap e8.",
    "Quand un pion blanc atteint la huitième rangée (rangée 8), il peut se transformer en n’importe quelle pièce — presque toujours en dame. Touchez e8.",
    "Erreicht ein weißer Bauer die achte Reihe (Reihe 8), kann er sich in eine beliebige Figur verwandeln — fast immer in eine Dame. Tippe e8.",
    "Quando un pedone bianco raggiunge l’ottava traversa (riga 8) può trasformarsi in qualsiasi pezzo — quasi sempre in donna. Tocca e8.",
    "Когда белая пешка достигает восьмой горизонтали (ряд 8), она может превратиться в любую фигуру — почти всегда в ферзя. Коснитесь e8.",
    "当白兵到达第八横线（第 8 行）时，它可升变为任意棋子——几乎总是后。点按 e8。",
    "जब सफ़ेद प्यादा आठवीं रैंक (पंक्ति 8) तक पहुँचता है, तो यह किसी भी मोहरे में बदल सकता है — लगभग हमेशा वज़ीर में। e8 पर टैप करें।")

# ── Settings sheet (hamburger menu) ─────────────────────────────────────────
add("Podešavanja", "Settings", "Réglages", "Einstellungen", "Impostazioni", "Настройки", "设置", "सेटिंग्स")
add("Težina", "Difficulty", "Difficulté", "Schwierigkeit", "Difficoltà", "Сложность", "难度", "कठिनाई")
add("Jezik", "Language", "Langue", "Sprache", "Lingua", "Язык", "语言", "भाषा")
add("Sistem", "System", "Système", "System", "Sistema", "Системный", "跟随系统", "सिस्टम")
add("Veći nivo = jača igra.", "Higher level = stronger play.", "Niveau plus élevé = jeu plus fort.", "Höhere Stufe = stärkeres Spiel.", "Livello più alto = gioco più forte.", "Выше уровень — сильнее игра.", "等级越高，棋力越强。", "उच्च स्तर = मजबूत खेल।")
# Stockfish level names ("Srednje" reused from the puzzle difficulty key)
add("Početnik", "Beginner", "Débutant", "Anfänger", "Principiante", "Новичок", "初学者", "शुरुआती")
add("Amater", "Amateur", "Amateur", "Amateur", "Amatore", "Любитель", "业余", "शौकिया")
add("Napredno", "Advanced", "Avancé", "Fortgeschritten", "Avanzato", "Продвинутый", "高级", "उन्नत")
add("Ekspert", "Expert", "Expert", "Experte", "Esperto", "Эксперт", "专家", "विशेषज्ञ")
add("Maksimalno", "Maximum", "Maximum", "Maximum", "Massimo", "Максимум", "最大", "अधिकतम")

# Settings translations
add("Klasična", "Classic", "Classique", "Klassisch", "Classico", "Классическая", "经典", "क्लासिक")
add("Šumska", "Forest", "Forêt", "Wald", "Foresta", "Лесная", "森林", "वन")
add("Drvo", "Wood", "Bois", "Holz", "Legno", "Дерево", "木质", "लकड़ी")
add("Ugalj", "Charcoal", "Charbon", "Kohle", "Carbonella", "Уголь", "木炭", "कोयला")
add("Žalfija", "Sage", "Sauge", "Salbei", "Salvia", "Шалфей", "鼠尾草", "सेज")
add("Glina", "Clay", "Argile", "Ton", "Argilla", "Глина", "陶土", "मिट्टी")
add("Tabla", "Board", "Échiquier", "Brett", "Scacchiera", "Доска", "棋盘", "बोर्ड")
add("Tema table", "Board Theme", "Thème de l'échiquier", "Brett-Thema", "Tema della scacchiera", "Тема доски", "棋盘主题", "बोर्ड थीम")
add("Prikaži koordinate", "Show Coordinates", "Afficher les coordonnées", "Koordinaten anzeigen", "Mostra coordinate", "Показывать координаты", "显示坐标", "निर्देशांक दिखाएं")
add("Prikaži poslednji potez", "Show Last Move", "Afficher le dernier coup", "Letzten Zug anzeigen", "Mostra l'ultima mossa", "Показывать последний ход", "显示最后一步", "अंतिम चाल दिखाएं")
add("Prikaži moguća polja", "Show Legal Moves", "Afficher les coups légaux", "Legale Züge anzeigen", "Mostra mosse legali", "Показывать возможные ходы", "显示合法走法", "वैध चालें दिखाएं")
add("Figure", "Pieces", "Pièces", "Figuren", "Pezzi", "Фигуры", "棋子", "मोहरे")
add("Stil", "Style", "Style", "Stil", "Stile", "Стиль", "风格", "शैली")
add("Igra i pravila", "Game & Rules", "Jeu & Règles", "Spiel & Regeln", "Gioco & Regole", "Игра и правила", "游戏与规则", "खेल और नियम")
add("Automatska promocija u damu", "Auto Promote to Queen", "Promotion automatique en dame", "Automatische Damen-Umwandlung", "Promozione automatica a donna", "Автопревращение в ферзя", "自动升变为后", "वज़ीर में स्वचालित पदोन्नति")
add("Rotiraj tablu u lokalnoj igri", "Rotate Board in Local Play", "Tourner l'échiquier en jeu local", "Brett im lokalen Spiel drehen", "Ruota la scacchiera nel gioco locale", "Поворачивать доску в локальной игре", "在本地对战中旋转棋盘", "स्थानीय खेल में board घुमाएँ")
add("Izgled", "Appearance", "Apparence", "Aussehen", "Aspetto", "Оформление", "外观", "रूप")
add("Svetla", "Light", "Clair", "Hell", "Chiaro", "Светлая", "浅色", "हल्का")
add("Tamna", "Dark", "Sombre", "Dunkel", "Scuro", "Тёмная", "深色", "गहरा")
add("Ostalo", "Other", "Autre", "Sonstiges", "Altro", "Другое", "其他", "अन्य")
add("Igraonica", "Gameroom", "Gameroom", "Spielzimmer", "Gameroom", "Игровая комната", "游戏室", "गेमरूम")
add("Staklene", "Glass", "Verre", "Glas", "Vetro", "Стеклянные", "玻璃", "कांच")
add("Reljef", "Relief", "Relief", "Relief", "Rilievo", "Рельеф", "浮雕", "उभार")
add("Rez", "Cut", "Découpe", "Schnitt", "Taglio", "Срез", "切面", "कट")
add("Prevlačenje levo/desno", "Swipe left/right", "Glisser gauche/droite", "Wischen links/rechts", "Scorri sinistra/destra", "Проведите влево/вправо", "左右滑动", "बाएं/दाएं स्वाइप करें")
add("Prevlačenje gore/dole", "Swipe up/down", "Glisser haut/bas", "Wischen oben/unten", "Scorri su/giù", "Проведите вверх/вниз", "上下滑动", "ऊपर/नीचे स्वाइप करें")

# Chess AI and Stockfish Level Name Proposals
add("Lokalni AI: Početnik", "Local AI: Beginner", "IA locale: Débutant", "Lokale KI: Anfänger", "IA locale: Principiante", "Локальный ИИ: Новичок", "本地 AI：初学者", "स्थानीय एआई: शुरुआती")
add("Lokalni AI: Amater", "Local AI: Amateur", "IA locale: Amateur", "Lokale KI: Amateur", "IA locale: Dilettante", "Локальный ИИ: Любитель", "本地 AI：业余", "स्थानीय एआई: शौकिया")
add("Lokalni AI: Napredni", "Local AI: Advanced", "IA locale: Avancé", "Lokale KI: Fortgeschritten", "IA locale: Avanzato", "Локальный ИИ: Продвинутый", "本地 AI：高级", "स्थानीय एआई: उन्नत")

# Missing translations added on July 8, 2026
add("Zvuk", "Sound", "Son", "Ton", "Suono", "Звук", "声音", "ध्वनि")
add("Vibracija", "Haptics", "Vibrations", "Vibration", "Vibrazione", "Вибрация", "振动反馈", "कंपन")
add("Ostalo", "Other", "Autre", "Sonstiges", "Altro", "Другое", "其他", "अन्य")
add("O aplikaciji", "About", "À propos", "Über die App", "Informazioni", "О приложении", "关于应用", "ऐप के बारे में")
add("Verzija %@", "Version %@", "Version %@", "Version %@", "Versione %@", "Версия %@", "版本 %@", "संस्करण %@")
add("Ova aplikacija je otvorenog koda, koristi Stockfish šahovski pokretač pod GPLv3 licencom i preuzima šahovske zadatke iz slobodne Lichess baze.", "This app is open-source, runs the Stockfish engine under GPLv3, and fetches puzzles from the free Lichess database.", "Cette application est open-source, utilise le moteur Stockfish sous GPLv3 et récupère les problèmes de la base libre Lichess.", "Diese App ist Open-Source, nutzt die Stockfish-Engine unter GPLv3 und lädt Aufgaben aus der freien Lichess-Datenbank.", "Questa app è open-source, utilizza il motore Stockfish sotto licenza GPLv3 e scarica i problemi dal database gratuito di Lichess.", "Это приложение с открытым исходным кодом, использует шахматный движок Stockfish под лицензией GPLv3 и загружает задачи из свободной базы Lichess.", "本应用为开源软件，在 GPLv3 许可下运行 Stockfish 引擎，并从免费的 Lichess 数据库获取谜题。", "यह ऐप ओपन-सोर्स है, GPLv3 के तहत स्टॉकफ़िश इंजन चलाता है, और मुफ़्त Lichess डेटाबेस से पहेलियाँ प्राप्त करता है।")
add("Igraj sa prijateljem", "Play vs Friend", "Jouer contre un ami", "Gegen einen Freund spielen", "Gioca contro un amico", "Играть с другом", "双人对弈", "दोस्त के खिलाफ खेलें")
add("Šahovski sat", "Chess Clock", "Pendule d'échecs", "Schach-Uhr", "Orologio da scacchi", "Шахматные часы", "棋钟", "शतरंज की घड़ी")
add("Potezi", "Moves", "Coups", "Züge", "Mosse", "Ходы", "步数", "चालें")
add("Zvanični svetski blic", "Official world blitz", "Blitz mondial officiel", "Offizieller Welt-Blitz", "Blitz mondiale ufficiale", "Официальный мировой блиц", "官方世界超快棋", "आधिकारिक विश्व ब्लिट्ज़")
add("Stara škola blica", "Old school blitz", "Blitz à l'ancienne", "Klassischer Blitz", "Blitz vecchia scuola", "Старошкольный блиц", "传统超快棋", "पुराने ढर्रे का ब्लिट्ज़")
add("Turnirski blic", "Tournament blitz", "Blitz de tournoi", "Turnier-Blitz", "Blitz da torneo", "Турнирный блиц", "锦标赛超快棋", "टूर्नामेंट ब्लिट्ज़")
add("Zvanični svetski rapid", "Official world rapid", "Rapid mondial officiel", "Offizielles Welt-Rapid", "Rapid mondiale ufficiale", "Официальный мировой рапид", "官方世界快棋", "आधिकारिक विश्व रैपिड")
add("Popularni online rapid", "Popular online rapid", "Rapide en ligne populaire", "Popularer Online-Rapid", "Rapid online popolare", "Популярный онлайн-рапид", "热门线上快棋", "लोकप्रिय ऑनलाइन रैपिड")
add("Lokalni turniri", "Local tournaments", "Tournois locaux", "Lokale Turniere", "Tornei locali", "Местные турниры", "地方锦标赛", "स्थानीय टूर्नामेंट")
add("Turniri kandidata / FIDE", "Candidates / FIDE tournaments", "Tournois des Candidats / FIDE", "Kandidaten- / FIDE-Turniere", "Tornei dei Candidati / FIDE", "Турниры претендентов / FIDE", "候选人赛 / FIDE 锦标赛", "उम्मीदवार / FIDE टूर्नामेंट")
add("Domaća liga", "National league", "Ligue nationale", "Nationale Liga", "Lega nazionale", "Национальная лига", "国家联赛", "राष्ट्रीय लीग")
add("Vreme je isteklo!", "Time's up!", "Temps écoulé !", "Zeit abgelaufen!", "Tempo scaduto!", "Время истекло!", "时间到！", "समय समाप्त!")
add("Poteza: %d", "Moves: %d", "Coups : %d", "Züge: %d", "Mosse: %d", "Ходов: %d", "步数：%d", "चालें: %d")
# Šahovski sat (dizajnerski pregled, Task 9, spec § 14) — isti prevodi kao Android `Loc.kt`.
add("Blic", "Blitz", "Blitz", "Blitz", "Blitz", "Блиц", "快棋", "ब्लिट्ज़")
add("Ubrzani šah", "Rapid", "Rapide", "Schnellschach", "Rapid", "Рапид", "快速棋", "रैपिड")
add("Klasični šah", "Classical", "Classique", "Klassisch", "Classico", "Классика", "慢棋", "क्लासिकल")
add("Vremenska kontrola", "Time control", "Contrôle du temps", "Zeitkontrolle", "Controllo del tempo", "Контроль времени", "时间控制", "समय नियंत्रण")
add("Objašnjenje pravila", "Rules explanation", "Explication des règles", "Regelerklärung", "Spiegazione delle regole", "Объяснение правил", "规则说明", "नियमों की व्याख्या")
add("Resetuj sat", "Reset the clock", "Réinitialiser l'horloge", "Uhr zurücksetzen", "Reimposta l'orologio", "Сбросить часы", "重置棋钟", "घड़ी रीसेट करें")
add("Pusti sat", "Start the clock", "Démarrer l'horloge", "Uhr starten", "Avvia l'orologio", "Запустить часы", "启动棋钟", "घड़ी शुरू करें")
add("Pauziraj sat", "Pause the clock", "Mettre l'horloge en pause", "Uhr pausieren", "Metti in pausa l'orologio", "Поставить часы на паузу", "暂停棋钟", "घड़ी रोकें")
add("Objašnjenje vremenskih kontrola", "Time Control Explanations", "Explications des contrôles du temps", "Erklärung der Zeitkontrollen", "Spiegazione dei controlli di tempo", "Объяснение контроля времени", "时间控制说明", "समय नियंत्रण स्पष्टीकरण")
add("3 minuta + 2 sekunde inkrementa. Zvanični format na Svetskim prvenstvima u blicu.", "3 minutes + 2 seconds increment. Official format for the World Blitz Championships.", "3 minutes + 2 secondes d'incrément. Format officiel des championnats du monde de blitz.", "3 Minuten + 2 Sekunden Inkrement. Offizielles Format bei den Blitz-Weltmeisterschaften.", "3 minuti + 2 secondi di incremento. Formato ufficiale nei Campionati mondiali blitz.", "3 минуты + 2 секунды добавления. Официальный формат чемпионатов мира по блицу.", "3 分钟 + 2 秒增量。世界超快棋锦标赛官方格式。", "3 मिनट + 2 सेकंड की वृद्धि। विश्व ब्लिट्ज़ चैंपियनशिप के लिए आधिकारिक प्रारूप।")
add("Čistih 5 minuta bez inkrementa. Stara škola blica.", "Straight 5 minutes with no increment. Old school blitz.", "5 minutes brutes sans incrément. Blitz à l'ancienne.", "Glatte 5 Minuten ohne Inkrement. Klassischer Blitz.", "5 minuti senza incremento. Blitz vecchia scuola.", "Чистые 5 минут без добавления. Старошкольный блиц.", "无增量的纯 5 分钟。传统超快棋。", "बिना किसी वृद्धि के सीधे 5 मिनट। पुराने ढर्रे का ब्लिट्ज़।")
add("5 minuta + 3 sekunde inkrementa. Koristi se na jačim online turnirima.", "5 minutes + 3 seconds increment. Used in competitive online tournaments.", "5 minutes + 3 secondes d'incrément. Utilisé dans les tournois en ligne compétitifs.", "5 Minuten + 3 Sekunden Inkrement. Wird in wettbewerbsfähigen Online-Turnieren verwendet.", "5 minuti + 3 secondi di incremento. Usato nei tornei online competitivi.", "5 минут + 3 секунды добавления. Используется в сильных онлайн-турнирах.", "5 分钟 + 3 秒增量。用于竞争性线上锦标赛。", "5 मिनट + 3 सेकंड की वृद्धि। प्रतिस्पर्धी ऑनलाइन टूर्नामेंट में उपयोग किया जाता है।")
add("15 minuta + 10 sekundi inkrementa. Zvanični FIDE format za Svetska prvenstva.", "15 minutes + 10 seconds increment. Official FIDE format for the World Rapid Championships.", "15 minutes + 10 secondes d'incrément. Format FIDE officiel pour les championnats du monde de rapide.", "15 Minuten + 10 Sekunden Inkrement. Offizielles FIDE-Format für die Rapid-Weltmeisterschaften.", "15 minuti + 10 secondi di incremento. Formato FIDE ufficiale per i Campionati mondiali rapid.", "15 минут + 10 секунд добавления. Официальный формат FIDE для чемпионатов мира по рапиду.", "15 分钟 + 10 秒增量。世界快棋锦标赛官方 FIDE 格式。", "15 मिनट + 10 सेकंड की वृद्धि। विश्व रैपिड चैंपियनशिप के लिए आधिकारिक FIDE प्रारूप।")
add("10 minuta + 5 sekundi inkrementa. Popularan online format, ozbiljniji od blica.", "10 minutes + 5 seconds increment. Popular online format, more serious than blitz.", "10 minutes + 5 secondes d'incrément. Format en ligne populaire, plus sérieux que le blitz.", "10 Minuten + 5 Sekunden Inkrement. Beliebtes Online-Format, ernsthafter als Blitz.", "10 minuti + 5 secondi di incremento. Popolare formato online, più serio del blitz.", "10 минут + 5 секунд добавления. Популярный онлайн-формат, более серьезный, чем блиц.", "10 分钟 + 5 秒增量。热门线上格式，比超快棋更正规。", "10 मिनट + 5 सेकंड की वृद्धि। लोकप्रिय ऑनलाइन प्रारूप, ब्लिट्ज़ से अधिक गंभीर।")
add("25 minuta + 10 sekundi inkrementa. Čest format na lokalnim turnirima.", "25 minutes + 10 seconds increment. Common format for local tournaments.", "25 minutes + 10 secondes d'incrément. Format courant pour los tournois locaux.", "25 Minuten + 10 Sekunden Inkrement. Häufiges Format bei lokalen Turnieren.", "25 minuti + 10 secondi di incremento. Formato comune nei tornei locali.", "25 минут + 10 секунд добавления. Распространенный формат местных турниров.", "25 分钟 + 10 秒增量。地方锦标赛的常见格式。", "25 मिनट + 10 सेकंड की वृद्धि। स्थानीय टूर्नामेंट के लिए सामान्य प्रारूप।")
add("90 minuta za 40 poteza, potom +30 minuta, uz 30s inkrementa. Format za svetske šampionate.", "90 minutes for 40 moves, then +30 minutes, with a 30s increment. Format for world championships.", "90 minutes pour 40 coups, puis +30 minutes, avec un incrément de 30s. Format des championnats du monde.", "90 Minuten für 40 Züge, dann +30 Minuten, bei 30s Inkrement. Format für Weltmeisterschaften.", "90 minuti per 40 mosse, poi +30 minuti, con incremento di 30s. Formato per campionati mondiali.", "90 минут на 40 ходов, затем +30 минут, с добавлением 30с. Формат чемпионатов мира.", "40 步棋 90 分钟，之后 +30 分钟，每步增加 30 秒。世界锦标赛格式。", "40 चालों के लिए 90 मिनट, फिर +30 मिनट, 30s की वृद्धि के साथ। विश्व चैंपियनशिप के लिए प्रारूप।")
add("90 minuta za celu partiju uz dodavanje od 30 sekundi po potezu (format domaćih liga).", "90 minutes for the entire game with a 30-second increment per move (national league format).", "90 minutes pour toute la partie avec un incrément de 30 secondes par coup (format ligue nationale).", "90 Minuten für die gesamte Partie mit 30 Sekunden Inkrement pro Zug (Format der nationalen Liga).", "90 minuti per l'intera partita con incremento di 30 secondi per mossa (formato lega nazionale).", "90 минут на всю партию с добавлением 30 секунд на ход (формат национальной лиги).", "整场比赛 90 分钟，每步增加 30 秒（国家联赛格式）。", "पूरे खेल के लिए 90 मिनट और प्रति चाल 30 सेकंड की वृद्धि (राष्ट्रीय लीग प्रारूप)।")
add("Početnik", "Beginner", "Débutant", "Anfänger", "Principiante", "Новичок", "初学者", "शुरुआती")
add("Težina protivnika", "Opponent Difficulty", "Difficulté de l'adversaire", "Gegnerstärke", "Difficoltà avversario", "Сложность противника", "对手难度", "प्रतिद्वंद्वी कठिनाई")
add("Predaja", "Resign", "Abandonner", "Aufgeben", "Abbandona", "Сдаться", "认输", "इस्तीफा")
add("Predaj", "Resign", "Abandonner", "Aufgeben", "Abbandona", "Сдаться", "认输", "इस्तीफा")
# Task 4 dizajnerskog pregleda (spec § 5): Igra — akciona traka, kartica igrača, kraj partije.
add("Više", "More", "Plus", "Mehr", "Altro", "Ещё", "更多", "और")
# Protivnici nalik ljudima (`OpponentPickerView`)
add("Provera nije uspela. Pokušaj ponovo.", "The check didn’t work. Try again.", "La vérification a échoué. Réessaie.", "Die Prüfung ist fehlgeschlagen. Versuch es noch einmal.", "La verifica non è riuscita. Riprova.", "Проверка не удалась. Попробуй ещё раз.", "检查失败，请重试。", "जाँच नहीं हो पाई। फिर से कोशिश करें।")
add("Vežba je završena", "Practice complete", "Exercice terminé", "Übung abgeschlossen", "Esercizio completato", "Упражнение завершено", "练习完成", "अभ्यास पूरा हुआ")
add("Igraš kao", "You play as", "Ta couleur", "Deine Farbe", "Il tuo colore", "Твой цвет", "执棋方", "तुम्हारा रंग")
add("Ti biraš jačinu", "You set the strength", "Tu choisis le niveau", "Du wählst die Stärke", "Scegli tu la forza", "Силу выбираешь ты", "棋力由你选择", "ताकत तुम चुनो")
add("Najjače", "Strongest", "Niveau maximal", "Maximale Stärke", "Forza massima", "Максимум", "最强", "सबसे मज़बूत")
add("Jačina", "Strength", "Niveau", "Stärke", "Forza", "Сила", "棋力", "ताकत")
add("Protivnik", "Opponent", "Adversaire", "Gegner", "Avversario", "Соперник", "对手", "प्रतिद्वंद्वी")
add("Šest likova koji igraju kao ljudi, ili Chessko", "Six characters who play like people, or Chessko", "Six personnages qui jouent comme des humains, ou Chessko", "Sechs Charaktere, die wie Menschen spielen, oder Chessko", "Sei personaggi che giocano come persone, oppure Chessko", "Шесть персонажей, играющих как люди, или Chessko", "六位像真人一样下棋的角色，或 Chessko", "छह पात्र जो इंसानों की तरह खेलते हैं, या Chessko")
add("Na istom uređaju", "On the same device", "Sur le même appareil", "Auf demselben Gerät", "Sullo stesso dispositivo", "На одном устройстве", "在同一台设备上", "एक ही डिवाइस पर")
add("Svako na svom uređaju", "Each on their own device", "Chacun sur son appareil", "Jeder auf seinem Gerät", "Ognuno sul proprio dispositivo", "Каждый на своём устройстве", "各用各的设备", "हर कोई अपने डिवाइस पर")
add("Za partiju na pravoj tabli", "For a game on a real board", "Pour une partie sur un vrai échiquier", "Für eine Partie am echten Brett", "Per una partita su una scacchiera vera", "Для партии за настоящей доской", "用于真实棋盘对局", "असली बोर्ड पर बाज़ी के लिए")
add("Izaberi protivnika", "Choose an opponent", "Choisis un adversaire", "Wähle einen Gegner", "Scegli un avversario", "Выбери соперника", "选择对手", "प्रतिद्वंद्वी चुनें")
add("Igraj", "Play", "Jouer", "Spielen", "Gioca", "Играть", "开始", "खेलें")
add("%@ razmišlja", "%@ is thinking", "%@ réfléchit", "%@ denkt nach", "%@ sta pensando", "%@ думает", "%@正在思考", "%@ सोच रहा है")
add("Nasumično", "Random", "Au hasard", "Zufällig", "Casuale", "Случайно", "随机", "यादृच्छिक")
add("Mila", "Mila", "Mila", "Mila", "Mila", "Мила", "米拉", "मिला")
add("Stojan", "Stojan", "Stojan", "Stojan", "Stojan", "Стоян", "斯托扬", "स्तोयान")
add("Vera", "Vera", "Vera", "Vera", "Vera", "Вера", "薇拉", "वेरा")
add("Luka", "Luka", "Luka", "Luka", "Luka", "Лука", "卢卡", "लुका")
add("Nina", "Nina", "Nina", "Nina", "Nina", "Нина", "妮娜", "नीना")
add("Viktor", "Viktor", "Viktor", "Viktor", "Viktor", "Виктор", "维克托", "विक्टर")
add("Tek uči i često previdi figuru", "Still learning, often leaves a piece hanging", "Débute et oublie souvent une pièce", "Lernt noch und übersieht oft eine Figur", "Sta imparando e lascia spesso un pezzo in presa", "Только учится и часто зевает фигуры", "还在学习，经常丢子", "अभी सीख रही है, अक्सर मोहरा गँवा देती है")
add("Voli napad, ponekad prenagli", "Loves to attack, sometimes too soon", "Aime attaquer, parfois trop vite", "Greift gern an, manchmal zu früh", "Ama attaccare, a volte troppo presto", "Любит атаку, иногда спешит", "喜欢进攻，有时操之过急", "हमला पसंद है, कभी-कभी जल्दबाज़ी करता है")
add("Rano rokira i čvrsto se brani", "Castles early and defends well", "Roque tôt et défend solidement", "Rochiert früh und verteidigt solide", "Arrocca presto e difende con solidità", "Рано рокируется и крепко защищается", "早早易位，防守稳固", "जल्दी कैसलिंग करती है और मज़बूती से बचाव करती है")
add("Voli otvorene partije", "Likes open games", "Aime les parties ouvertes", "Mag offene Partien", "Ama le partite aperte", "Любит открытые партии", "喜欢开放性局面", "खुली बाज़ियाँ पसंद हैं")
add("Strpljiva, retko greši", "Patient, rarely slips", "Patiente, se trompe rarement", "Geduldig, macht selten Fehler", "Paziente, sbaglia di rado", "Терпелива, редко ошибается", "耐心，很少失误", "धैर्यवान, कम गलती करती है")
add("Napada i kažnjava greške", "Attacks and punishes mistakes", "Attaque et punit les erreurs", "Greift an und bestraft Fehler", "Attacca e punisce gli errori", "Атакует и наказывает за ошибки", "主动进攻，惩罚失误", "हमला करता है और गलतियों की सज़ा देता है")
add("Nova partija", "New game", "Nouvelle partie", "Neue Partie", "Nuova partita", "Новая партия", "新对局", "नई बाज़ी")
add("Analiza", "Analysis", "Analyse", "Analyse", "Analisi", "Анализ", "分析", "विश्लेषण")
add("Podeli", "Share", "Partager", "Teilen", "Condividi", "Поделиться", "分享", "साझा करें")
add("Vrati", "Undo", "Retour", "Zurück", "Indietro", "Назад", "悔棋", "पूर्ववत")
add("Šah", "Check", "Échec", "Schach", "Scacco", "Шах", "将军", "शह")
add("Na potezu", "To move", "Au trait", "Am Zug", "Al tratto", "Ходит", "轮到走棋", "चाल की बारी")
add("Potezi će se pojaviti ovde", "Moves will appear here", "Les coups apparaîtront ici", "Züge erscheinen hier", "Le mosse appariranno qui", "Ходы появятся здесь", "着法将显示在这里", "चालें यहाँ दिखेंगी")
add("igra crnima", "plays Black", "joue les Noirs", "spielt Schwarz", "gioca con il Nero", "играет чёрными", "执黑", "काले मोहरों से")
add("igra belima", "plays White", "joue les Blancs", "spielt Weiß", "gioca con il Bianco", "играет белыми", "执白", "सफ़ेद मोहरों से")
# Task 5 (§ 7): opisi za čitač ekrana u traci datuma na Zadacima (prevodi iz Android `Loc.kt`).
add("Prethodni dan", "Previous day", "Jour précédent", "Vorheriger Tag", "Giorno precedente", "Предыдущий день", "上一天", "पिछला दिन")
add("Rešeno", "Solved", "Résolu", "Gelöst", "Risolto", "Решено", "已解决", "हल हो गया")
add("Mat · pobeda belih", "Checkmate · White wins", "Échec et mat · victoire des Blancs", "Matt · Sieg für Weiß", "Scacco matto · vince il Bianco", "Мат · победа белых", "将死 · 白方胜", "शह और मात · सफ़ेद की जीत")
add("Mat · pobeda crnih", "Checkmate · Black wins", "Échec et mat · victoire des Noirs", "Matt · Sieg für Schwarz", "Scacco matto · vince il Nero", "Мат · победа чёрных", "将死 · 黑方胜", "शह और मात · काले की जीत")
add("Partija je predata · pobeda belih", "Game resigned · White wins", "Partie abandonnée · victoire des Blancs", "Partie aufgegeben · Sieg für Weiß", "Partita abbandonata · vince il Bianco", "Партия сдана · победа белых", "已认输 · 白方胜", "बाज़ी छोड़ी गई · सफ़ेद की जीत")
add("Partija je predata · pobeda crnih", "Game resigned · Black wins", "Partie abandonnée · victoire des Noirs", "Partie aufgegeben · Sieg für Schwarz", "Partita abbandonata · vince il Nero", "Партия сдана · победа чёрных", "已认输 · 黑方胜", "बाज़ी छोड़ी गई · काले की जीत")
add("Pregled partije", "Game Review", "Analyse de la partie", "Partieanalyse", "Revisione partita", "Обзор партии", "复盘分析", "खेल समीक्षा")
add("Početna pozicija", "Initial position", "Position initiale", "Ausgangsposition", "Posizione iniziale", "Начальная позиция", "初始位置", "प्रारंभिक स्थिति")
add("Potez %d od %d", "Move %d of %d", "Coup %d sur %d", "Zug %d von %d", "Mossa %d di %d", "Ход %d из %d", "第 %d 步（共 %d 步）", "चाल %d / %d")
# Izgled „Veče", ekran Igra: naslov ko je na potezu, poslednji potez, pregled partije.
add("Ti si na potezu", "Your turn", "À toi de jouer", "Du bist am Zug", "Tocca a te", "Твой ход", "轮到你了", "तुम्हारी चाल")
add("Beli je na potezu", "White to move", "Aux Blancs de jouer", "Weiß am Zug", "Muove il Bianco", "Ход белых", "白方走棋", "सफ़ेद की चाल")
add("Crni je na potezu", "Black to move", "Aux Noirs de jouer", "Schwarz am Zug", "Muove il Nero", "Ход чёрных", "黑方走棋", "काले की चाल")
add("Poslednji potez: %@", "Last move: %@", "Dernier coup : %@", "Letzter Zug: %@", "Ultima mossa: %@", "Последний ход: %@", "上一步：%@", "पिछली चाल: %@")
add("oko %@", "about %@", "environ %@", "etwa %@", "circa %@", "около %@", "约 %@", "लगभग %@")
add("Prethodni", "Previous", "Précédent", "Zurück", "Precedente", "Предыдущий", "上一步", "पिछला")
add("Sledeći", "Next", "Suivant", "Weiter", "Successivo", "Следующий", "下一步", "अगला")
add("Kraj", "End", "Fin", "Ende", "Fine", "Конец", "末尾", "अंत")
add("Evaluaciona traka", "Evaluation bar", "Barre d'évaluation", "Bewertungsleiste", "Barra di valutazione", "Шкала оценки", "局面评估条", "मूल्यांकन पट्टी")
add("Prikazuje ocenu pozicije u realnom vremenu pored table", "Shows real-time position evaluation next to the board", "Affiche l'évaluation en temps réel à côté de l'échiquier", "Zeigt die Stellungsbewertung in Echtzeit neben dem Brett", "Mostra la valutazione della posizione in tempo reale accanto alla scacchiera", "Показывает оценку позиции в реальном времени рядом с доской", "在棋盘旁实时显示局面优劣评估", "बोर्ड के बगल में वास्तविक समय में स्थिति का मूल्यांकन दिखाता है")

# ── Put (Faza 4a) ───────────────────────────────────────────────────────────
# "Nastavi" vec postoji gore (dijalog "Napustiti partiju?") i namerno se
# ne duplira — isti smisao, isti kljuc.
add("Put", "Path", "Parcours", "Pfad", "Percorso", "Путь", "路径", "पथ")
add("Vežba", "Practice", "Entraînement", "Übung", "Esercizio", "Практика", "练习", "अभ्यास")
add("Partija", "Game", "Partie", "Partie", "Partita", "Партия", "对局", "बाज़ी")
add("Test", "Test", "Test", "Test", "Test", "Тест", "测验", "परीक्षा")
add("Vežba · %lld", "Practice · %lld", "Entraînement · %lld", "Übung · %lld", "Esercizio · %lld", "Практика · %lld", "练习 · %lld", "अभ्यास · %lld")
add("Test · %lld", "Test · %lld", "Test · %lld", "Test · %lld", "Test · %lld", "Тест · %lld", "测验 · %lld", "परीक्षा · %lld")
add("Trenutno poglavlje", "Current chapter", "Chapitre en cours", "Aktuelles Kapitel", "Capitolo in corso", "Текущая глава", "当前章节", "वर्तमान अध्याय")
add("Cilj za danas je ispunjen", "Today's goal met", "Objectif du jour atteint", "Tagesziel erreicht", "Obiettivo di oggi raggiunto", "Цель на сегодня выполнена", "今日目标已完成", "आज का लक्ष्य पूरा")
add("Cilj za danas nije ispunjen", "Today's goal not met yet", "Objectif du jour non atteint", "Tagesziel noch nicht erreicht", "Obiettivo di oggi non ancora raggiunto", "Цель на сегодня ещё не выполнена", "今日目标尚未完成", "आज का लक्ष्य अभी पूरा नहीं हुआ")
add("Ceo put je pređen!", "The whole path is complete!", "Tout le parcours est terminé !", "Der ganze Pfad ist geschafft!", "Tutto il percorso è completato!", "Весь путь пройден!", "整条路径已完成！", "पूरा पथ पूरा हुआ!")
add("Put nije dostupan", "Path unavailable", "Parcours indisponible", "Pfad nicht verfügbar", "Percorso non disponibile", "Путь недоступен", "路径不可用", "पथ उपलब्ध नहीं")
add("Uskoro", "Coming soon", "Bientôt", "Demnächst", "Prossimamente", "Скоро", "即将推出", "जल्द आ रहा है")
add("Nastavi, korak %lld, %@", "Continue, step %lld, %@", "Continuer, étape %lld, %@", "Weiter, Schritt %lld, %@", "Continua, passo %lld, %@", "Продолжить, шаг %lld, %@", "继续，第 %lld 步，%@", "जारी रखें, चरण %lld, %@")
add("Korak %lld, %@, uskoro dostupno", "Step %lld, %@, coming soon", "Étape %lld, %@, bientôt disponible", "Schritt %lld, %@, demnächst verfügbar", "Passo %lld, %@, prossimamente", "Шаг %lld, %@, скоро", "第 %lld 步，%@，即将推出", "चरण %lld, %@, जल्द उपलब्ध")
add("Zaključano", "Locked", "Verrouillé", "Gesperrt", "Bloccato", "Заблокировано", "已锁定", "बंद")
add("Završeno", "Completed", "Terminé", "Abgeschlossen", "Completato", "Завершено", "已完成", "पूर्ण")
add("Zaključano — završi prethodne korake", "Locked — finish the earlier steps", "Verrouillé — termine les étapes précédentes", "Gesperrt — schließe die vorherigen Schritte ab", "Bloccato — completa i passi precedenti", "Заблокировано — завершите предыдущие шаги", "已锁定 — 请先完成前面的步骤", "बंद — पहले के चरण पूरे करें")
add("Završi korak", "Finish step", "Terminer l'étape", "Schritt abschließen", "Completa il passo", "Завершить шаг", "完成此步", "चरण पूरा करें")
add("Korak je završen", "Step completed", "Étape terminée", "Schritt abgeschlossen", "Passo completato", "Шаг завершён", "此步已完成", "चरण पूरा हो गया")

# ── Pokretac koraka `practice` / `test` (Faza 4a, Task 4) ───────────────────
add("Zadatak %lld od %lld", "Puzzle %lld of %lld", "Problème %lld sur %lld", "Aufgabe %lld von %lld", "Problema %lld di %lld", "Задача %lld из %lld", "第 %lld 题，共 %lld 题", "पहेली %lld / %lld")
add("Test mora biti rešen bez greške", "The test must be solved without mistakes", "Le test doit être réussi sans erreur", "Der Test muss fehlerfrei gelöst werden", "Il test va superato senza errori", "Тест нужно пройти без ошибок", "测验必须零失误通过", "परीक्षा बिना गलती के पूरी करनी होगी")
add("Greška — test kreće ispočetka", "Mistake — the test restarts", "Erreur — le test recommence", "Fehler — der Test beginnt von vorn", "Errore — il test ricomincia", "Ошибка — тест начинается заново", "失误 — 测验重新开始", "गलती — परीक्षा फिर से शुरू")
add("Nazad na Put", "Back to the path", "Retour au parcours", "Zurück zum Pfad", "Torna al percorso", "Назад к пути", "返回路径", "पथ पर वापस")
add("Korak nije dostupan", "Step unavailable", "Étape indisponible", "Schritt nicht verfügbar", "Passo non disponibile", "Шаг недоступен", "此步不可用", "चरण उपलब्ध नहीं")

# ── Pokretac koraka `game` (Faza 4a, Task 5) ───────────────────────────────
add("Korak se završava kad partija dođe do kraja.",
    "The step is completed once the game reaches its end.",
    "L'étape se termine lorsque la partie arrive à son terme.",
    "Der Schritt gilt als abgeschlossen, sobald die Partie zu Ende ist.",
    "Il passo si completa quando la partita arriva alla fine.",
    "Шаг завершается, когда партия доходит до конца.",
    "对局下到结束时，此步即完成。",
    "बाज़ी के अंत तक पहुँचने पर यह चरण पूरा हो जाता है।")


# ── Analiza partije (Faza 5) ───────────────────────────────────────
add("Analiza partije", "Game analysis", "Analyse de la partie", "Partieanalyse", "Analisi della partita", "Анализ партии", "对局分析", "गेम विश्लेषण")
add("Analiziraj partiju", "Analyse game", "Analyser la partie", "Partie analysieren", "Analizza la partita", "Анализировать партию", "分析对局", "गेम का विश्लेषण करें")
add("Analiziram…", "Analysing…", "Analyse en cours…", "Analysiere…", "Analisi in corso…", "Анализирую…", "分析中…", "विश्लेषण जारी…")
add("Tačnost belog", "White's accuracy", "Précision des blancs", "Genauigkeit Weiß", "Precisione del bianco", "Точность белых", "白方准确率", "सफ़ेद की सटीकता")
add("Tačnost crnog", "Black's accuracy", "Précision des noirs", "Genauigkeit Schwarz", "Precisione del nero", "Точность чёрных", "黑方准确率", "काले की सटीकता")
add("Prelomni potez", "Turning point", "Coup décisif", "Wendepunkt", "Mossa decisiva", "Переломный ход", "转折点", "निर्णायक चाल")
add("najbolji", "best", "meilleur", "bester", "migliore", "лучший", "最佳", "सर्वोत्तम")
add("odličan", "excellent", "excellent", "ausgezeichnet", "eccellente", "отличный", "优秀", "उत्कृष्ट")
add("dobar", "good", "bon", "gut", "buono", "хороший", "良好", "अच्छा")
add("netačnost", "inaccuracy", "imprécision", "Ungenauigkeit", "imprecisione", "неточность", "不精确", "अशुद्धि")
add("greška", "mistake", "erreur", "Fehler", "errore", "ошибка", "失误", "गलती")
add("promašaj", "blunder", "gaffe", "Patzer", "errore grave", "грубая ошибка", "严重失误", "भारी भूल")
add("Analiza nije uspela.", "Analysis failed.", "L’analyse a échoué.", "Analyse fehlgeschlagen.", "Analisi non riuscita.", "Анализ не удался.", "分析失败。", "विश्लेषण विफल रहा।")
add("Analiza nije dostupna — motor nije pronađen.", "Analysis unavailable — engine not found.", "Analyse indisponible — moteur introuvable.", "Analyse nicht verfügbar — Engine nicht gefunden.", "Analisi non disponibile — motore non trovato.", "Анализ недоступен — движок не найден.", "无法分析 — 未找到引擎。", "विश्लेषण उपलब्ध नहीं — इंजन नहीं मिला।")
add("Nema dovoljno poteza za analizu.", "Not enough moves to analyse.", "Pas assez de coups à analyser.", "Nicht genug Züge für die Analyse.", "Non ci sono abbastanza mosse da analizzare.", "Недостаточно ходов для анализа.", "棋步不足，无法分析。", "विश्लेषण के लिए पर्याप्त चालें नहीं।")


# ── Množine (dizajnerski pregled, Task 2, spec § 3) ─────────────────────────
add_plural("%lld mogućih poteza", {"sr": {"one": "%lld mogući potez", "few": "%lld moguća poteza", "other": "%lld mogućih poteza"}, "en": {"one": "%lld legal move", "other": "%lld legal moves"}, "fr": {"one": "%lld coup possible", "other": "%lld coups possibles"}, "de": {"one": "%lld möglicher Zug", "other": "%lld mögliche Züge"}, "it": {"one": "%lld mossa possibile", "other": "%lld mosse possibili"}, "ru": {"one": "%lld возможный ход", "few": "%lld возможных хода", "many": "%lld возможных ходов", "other": "%lld возможного хода"}, "zh-Hans": {"other": "%lld 个可走位置"}, "hi": {"one": "%lld संभव चाल", "other": "%lld संभव चालें"}})
# Task 6 dizajnerskog pregleda (spec § 6): analiza partije — tačnost i rečenica prelomnog poteza.
add("Premalo poteza za procenu tačnosti.", "Too few moves to estimate accuracy.", "Trop peu de coups pour estimer la précision.", "Zu wenige Züge, um die Genauigkeit zu schätzen.", "Troppe poche mosse per stimare la precisione.", "Слишком мало ходов для оценки точности.", "着法太少，无法评估准确率。", "सटीकता का अनुमान लगाने के लिए बहुत कम चालें।")
add("Beli propušta mat.", "White misses a mate.", "Les Blancs manquent un mat.", "Weiß verpasst ein Matt.", "Il Bianco si lascia sfuggire il matto.", "Белые упускают мат.", "白方错过了将杀。", "सफ़ेद मात देने का मौका चूक जाता है।")
add("Crni propušta mat.", "Black misses a mate.", "Les Noirs manquent un mat.", "Schwarz verpasst ein Matt.", "Il Nero si lascia sfuggire il matto.", "Чёрные упускают мат.", "黑方错过了将杀。", "काला मात देने का मौका चूक जाता है।")
add("Beli dozvoljava mat.", "White allows a mate.", "Les Blancs permettent un mat.", "Weiß lässt ein Matt zu.", "Il Bianco concede il matto.", "Белые допускают мат.", "白方让对手可以将杀。", "सफ़ेद मात होने देता है।")
add("Crni dozvoljava mat.", "Black allows a mate.", "Les Noirs permettent un mat.", "Schwarz lässt ein Matt zu.", "Il Nero concede il matto.", "Чёрные допускают мат.", "黑方让对手可以将杀。", "काला मात होने देता है।")
add_plural("Beli gubi oko %lld piona prednosti.", {"sr": {"one": "Beli gubi oko %lld piona prednosti.", "few": "Beli gubi oko %lld piona prednosti.", "other": "Beli gubi oko %lld piona prednosti."}, "en": {"one": "White loses about %lld pawn of advantage.", "other": "White loses about %lld pawns of advantage."}, "fr": {"one": "Les Blancs perdent environ %lld pion d'avantage.", "other": "Les Blancs perdent environ %lld pions d'avantage."}, "de": {"other": "Weiß verliert etwa %lld Bauern Vorteil."}, "it": {"one": "Il Bianco perde circa %lld pedone di vantaggio.", "other": "Il Bianco perde circa %lld pedoni di vantaggio."}, "ru": {"one": "Белые теряют преимущество примерно в %lld пешку.", "few": "Белые теряют преимущество примерно в %lld пешки.", "many": "Белые теряют преимущество примерно в %lld пешек.", "other": "Белые теряют преимущество примерно в %lld пешки."}, "zh-Hans": {"other": "白方损失约%lld个兵的优势。"}, "hi": {"one": "सफ़ेद लगभग %lld प्यादे की बढ़त गंवाता है।", "other": "सफ़ेद लगभग %lld प्यादों की बढ़त गंवाता है।"}})
add_plural("Crni gubi oko %lld piona prednosti.", {"sr": {"one": "Crni gubi oko %lld piona prednosti.", "few": "Crni gubi oko %lld piona prednosti.", "other": "Crni gubi oko %lld piona prednosti."}, "en": {"one": "Black loses about %lld pawn of advantage.", "other": "Black loses about %lld pawns of advantage."}, "fr": {"one": "Les Noirs perdent environ %lld pion d'avantage.", "other": "Les Noirs perdent environ %lld pions d'avantage."}, "de": {"other": "Schwarz verliert etwa %lld Bauern Vorteil."}, "it": {"one": "Il Nero perde circa %lld pedone di vantaggio.", "other": "Il Nero perde circa %lld pedoni di vantaggio."}, "ru": {"one": "Чёрные теряют преимущество примерно в %lld пешку.", "few": "Чёрные теряют преимущество примерно в %lld пешки.", "many": "Чёрные теряют преимущество примерно в %lld пешек.", "other": "Чёрные теряют преимущество примерно в %lld пешки."}, "zh-Hans": {"other": "黑方损失约%lld个兵的优势。"}, "hi": {"one": "काला लगभग %lld प्यादे की बढ़त गंवाता है।", "other": "काला लगभग %lld प्यादों की बढ़त गंवाता है।"}})

# ── Task 7 (dizajn § 8): Put — dnevni cilj, sažeta poglavlja ──
add_plural("Danas: %lld / %lld korak", {"sr": {"one": "Danas: %lld / %lld korak", "few": "Danas: %lld / %lld koraka", "other": "Danas: %lld / %lld koraka"}, "en": {"one": "Today: %lld / %lld step", "other": "Today: %lld / %lld steps"}, "fr": {"one": "Aujourd'hui : %lld / %lld étape", "other": "Aujourd'hui : %lld / %lld étapes"}, "de": {"one": "Heute: %lld / %lld Schritt", "other": "Heute: %lld / %lld Schritte"}, "it": {"one": "Oggi: %lld / %lld passo", "other": "Oggi: %lld / %lld passi"}, "ru": {"one": "Сегодня: %lld / %lld шаг", "few": "Сегодня: %lld / %lld шага", "many": "Сегодня: %lld / %lld шагов", "other": "Сегодня: %lld / %lld шага"}, "zh-Hans": {"other": "今天：%lld / %lld 步"}, "hi": {"one": "आज: %lld / %lld चरण", "other": "आज: %lld / %lld चरण"}})
add_plural("Danas: %lld / %lld zadatak", {"sr": {"one": "Danas: %lld / %lld zadatak", "few": "Danas: %lld / %lld zadatka", "other": "Danas: %lld / %lld zadataka"}, "en": {"one": "Today: %lld / %lld puzzle", "other": "Today: %lld / %lld puzzles"}, "fr": {"one": "Aujourd'hui : %lld / %lld problème", "other": "Aujourd'hui : %lld / %lld problèmes"}, "de": {"one": "Heute: %lld / %lld Aufgabe", "other": "Heute: %lld / %lld Aufgaben"}, "it": {"one": "Oggi: %lld / %lld problema", "other": "Oggi: %lld / %lld problemi"}, "ru": {"one": "Сегодня: %lld / %lld задача", "few": "Сегодня: %lld / %lld задачи", "many": "Сегодня: %lld / %lld задач", "other": "Сегодня: %lld / %lld задачи"}, "zh-Hans": {"other": "今天：%lld / %lld 题"}, "hi": {"one": "आज: %lld / %lld पहेली", "other": "आज: %lld / %lld पहेलियाँ"}})
add_plural("%lld koraka", {"sr": {"one": "%lld korak", "few": "%lld koraka", "other": "%lld koraka"}, "en": {"one": "%lld step", "other": "%lld steps"}, "fr": {"one": "%lld étape", "other": "%lld étapes"}, "de": {"one": "%lld Schritt", "other": "%lld Schritte"}, "it": {"one": "%lld passo", "other": "%lld passi"}, "ru": {"one": "%lld шаг", "few": "%lld шага", "many": "%lld шагов", "other": "%lld шага"}, "zh-Hans": {"other": "%lld 步"}, "hi": {"one": "%lld चरण", "other": "%lld चरण"}})
# ── Put, izgled „Veče": scena sa figurama i lista poglavlja ──
add("Tvoj put", "Your path", "Ton parcours", "Dein Pfad", "Il tuo percorso", "Твой путь", "你的路径", "तुम्हारा पथ")
add("Protiv Chesska", "Against Chessko", "Contre Chessko", "Gegen Chessko", "Contro Chessko", "Против Chessko", "对阵 Chessko", "Chessko के विरुद्ध")
add("%lld od %lld", "%lld of %lld", "%lld sur %lld", "%lld von %lld", "%lld di %lld", "%lld из %lld", "%lld / %lld", "%lld / %lld")
add("Lekcija", "Lesson", "Leçon", "Lektion", "Lezione", "Урок", "课程", "पाठ")
add("Prikaži korake", "Show steps", "Afficher les étapes", "Schritte anzeigen", "Mostra i passi", "Показать шаги", "显示步骤", "चरण दिखाओ")
add("Sakrij korake", "Hide steps", "Masquer les étapes", "Schritte ausblenden", "Nascondi i passi", "Скрыть шаги", "隐藏步骤", "चरण छिपाओ")
add_plural("%lld od %lld figura", {"sr": {"one": "%lld od %lld figure", "few": "%lld od %lld figure", "other": "%lld od %lld figura"}, "en": {"one": "%lld of %lld piece", "other": "%lld of %lld pieces"}, "fr": {"one": "%lld sur %lld pièce", "other": "%lld sur %lld pièces"}, "de": {"one": "%lld von %lld Figur", "other": "%lld von %lld Figuren"}, "it": {"one": "%lld su %lld pezzo", "other": "%lld su %lld pezzi"}, "ru": {"one": "%lld из %lld фигуры", "few": "%lld из %lld фигур", "many": "%lld из %lld фигур", "other": "%lld из %lld фигуры"}, "zh-Hans": {"other": "%lld / %lld 枚棋子"}, "hi": {"one": "%lld / %lld मोहरा", "other": "%lld / %lld मोहरे"}})
add_plural("%lld dana zaredom", {"sr": {"one": "%lld dan zaredom", "few": "%lld dana zaredom", "other": "%lld dana zaredom"}, "en": {"one": "%lld day in a row", "other": "%lld days in a row"}, "fr": {"one": "%lld jour d'affilée", "other": "%lld jours d'affilée"}, "de": {"one": "%lld Tag in Folge", "other": "%lld Tage in Folge"}, "it": {"one": "%lld giorno di fila", "other": "%lld giorni di fila"}, "ru": {"one": "%lld день подряд", "few": "%lld дня подряд", "many": "%lld дней подряд", "other": "%lld дня подряд"}, "zh-Hans": {"other": "连续 %lld 天"}, "hi": {"one": "लगातार %lld दिन", "other": "लगातार %lld दिन"}})
add_plural("%lld zadataka", {"sr": {"one": "%lld zadatak", "few": "%lld zadatka", "other": "%lld zadataka"}, "en": {"one": "%lld puzzle", "other": "%lld puzzles"}, "fr": {"one": "%lld problème", "other": "%lld problèmes"}, "de": {"one": "%lld Aufgabe", "other": "%lld Aufgaben"}, "it": {"one": "%lld problema", "other": "%lld problemi"}, "ru": {"one": "%lld задача", "few": "%lld задачи", "many": "%lld задач", "other": "%lld задачи"}, "zh-Hans": {"other": "%lld 题"}, "hi": {"one": "%lld पहेली", "other": "%lld पहेलियाँ"}})
# ── Task 8 (dizajn § 9): Lekcija — tabela vrednosti, kolicina figura, oznaka istrazivaca ──
add("neprocenjiv", "priceless", "inestimable", "unbezahlbar", "inestimabile", "бесценен", "无价", "अमूल्य")
add("%lld po strani", "%lld per side", "%lld par camp", "%lld pro Seite", "%lld per lato", "по %lld с каждой стороны", "每方 %lld 个", "प्रति पक्ष %lld")
add("Figura", "Piece", "Pièce", "Figur", "Pezzo", "Фигура", "棋子", "मोहरा")
add("Vrednost", "Value", "Valeur", "Wert", "Valore", "Ценность", "价值", "मूल्य")
add("Istraživač figura", "Piece explorer", "Explorateur de pièces", "Figuren-Explorer", "Esploratore dei pezzi", "Исследование фигур", "棋子探索", "मोहरा अन्वेषक")


# --- Analiza koja objašnjava i „Moje greške" (2.8)
add("Greška %lld od %lld", "Mistake %lld of %lld", "Erreur %lld sur %lld", "Fehler %lld von %lld", "Errore %lld di %lld", "Ошибка %lld из %lld", "第 %lld 个错误，共 %lld 个", "गलती %lld / %lld")
add("Bez većih grešaka", "No serious mistakes", "Pas d'erreur grave", "Keine groben Fehler", "Nessun errore grave", "Без серьёзных ошибок", "没有严重错误", "कोई बड़ी गलती नहीं")
add("Prethodna greška", "Previous mistake", "Erreur précédente", "Vorheriger Fehler", "Errore precedente", "Предыдущая ошибка", "上一个错误", "पिछली गलती")
add("Sledeća greška", "Next mistake", "Erreur suivante", "Nächster Fehler", "Errore successivo", "Следующая ошибка", "下一个错误", "अगली गलती")
add("Bolje: %@", "Better: %@", "Mieux : %@", "Besser: %@", "Meglio: %@", "Лучше: %@", "更好的走法：%@", "बेहतर: %@")
add("Protivnik sada matira u %lld.", "The opponent now mates in %lld.", "L'adversaire mate maintenant en %lld.", "Der Gegner setzt jetzt in %lld matt.", "L'avversario ora dà matto in %lld.", "Теперь соперник ставит мат в %lld.", "对手现在可在 %lld 步内将杀。", "अब प्रतिद्वंद्वी %lld चाल में मात देता है।")
add("Propušten mat u %lld.", "Missed mate in %lld.", "Mat en %lld manqué.", "Matt in %lld verpasst.", "Matto in %lld mancato.", "Упущен мат в %lld.", "错过了 %lld 步杀。", "%lld चाल की मात छूट गई।")
add("%@ na %@ ostaje bez odbrane.", "%@ on %@ is left undefended.", "%@ en %@ : sans défense.", "%@ auf %@ bleibt ohne Deckung.", "%@ in %@: senza difesa.", "%@ на %@ остаётся без защиты.", "%@（%@）失去保护。", "%@ (%@) बिना बचाव के रह जाता है।")
add("%@ na %@ nema dovoljno odbrane.", "%@ on %@ is not defended well enough.", "%@ en %@ : défense insuffisante.", "%@ auf %@ ist nicht ausreichend gedeckt.", "%@ in %@: difesa insufficiente.", "%@ на %@: защиты недостаточно.", "%@（%@）保护不足。", "%@ (%@) का बचाव पर्याप्त नहीं है।")
add("Dozvoljava viljušku: %@.", "Allows a fork: %@.", "Permet une fourchette : %@.", "Erlaubt eine Gabel: %@.", "Permette una forchetta: %@.", "Допускает вилку: %@.", "让对手形成双叫：%@。", "कांटे का मौका देता है: %@।")
add("Mogla je da se osvoji figura: %@ na %@.", "A piece could be won: %@ on %@.", "Une pièce était à gagner : %@ en %@.", "Hier war eine Figur zu gewinnen: %@ auf %@.", "Si poteva vincere un pezzo: %@ in %@.", "Можно было выиграть фигуру: %@ на %@.", "本可得子：%@（%@）。", "एक मोहरा जीता जा सकता था: %@ (%@)।")
add("Propuštena je viljuška.", "A fork was missed.", "Une fourchette a été manquée.", "Eine Gabel wurde verpasst.", "È stata mancata una forchetta.", "Упущена вилка.", "错过了双叫。", "कांटे का मौका छूट गया।")
add("Moje greške", "My mistakes", "Mes erreurs", "Meine Fehler", "I miei errori", "Мои ошибки", "我的错误", "मेरी गलतियाँ")
add("Za danas", "For today", "Pour aujourd'hui", "Für heute", "Per oggi", "На сегодня", "今天", "आज के लिए")
add("Naučeno", "Learned", "Apprises", "Gelernt", "Imparati", "Выучено", "已掌握", "सीखी हुई")
add("Vežbaj", "Practise", "S'entraîner", "Üben", "Allenati", "Тренироваться", "练习", "अभ्यास करें")
add("Danas nema grešaka za vežbu.", "No mistakes to practise today.", "Aucune erreur à travailler aujourd'hui.", "Heute gibt es keine Fehler zu üben.", "Oggi non ci sono errori da ripassare.", "Сегодня нет ошибок для тренировки.", "今天没有需要练习的错误。", "आज अभ्यास के लिए कोई गलती नहीं।")
add("Analiziraj partiju sa spiska, pa će tvoje greške doći ovde.", "Analyse a game from the list and your mistakes will show up here.", "Analyse une partie de la liste et tes erreurs apparaîtront ici.", "Analysiere eine Partie aus der Liste, dann erscheinen deine Fehler hier.", "Analizza una partita dell'elenco e i tuoi errori compariranno qui.", "Разберите партию из списка, и ваши ошибки появятся здесь.", "分析列表中的一盘棋，你的错误就会出现在这里。", "सूची से कोई गेम चुनकर उसका विश्लेषण करें, आपकी गलतियाँ यहाँ दिखेंगी।")
add("Još nema partija", "No games yet", "Pas encore de parties", "Noch keine Partien", "Ancora nessuna partita", "Партий пока нет", "还没有对局", "अभी कोई गेम नहीं")
add("Odigraj partiju i analiziraj je. Tvoje greške se zatim vraćaju kao zadaci, sve dok ih ne naučiš.", "Play a game and analyse it. Your mistakes then come back as puzzles until you have learned them.", "Joue une partie et analyse-la. Tes erreurs reviennent ensuite sous forme de problèmes, jusqu'à ce que tu les maîtrises.", "Spiele eine Partie und analysiere sie. Deine Fehler kommen dann als Aufgaben zurück, bis du sie beherrschst.", "Gioca una partita e analizzala. I tuoi errori tornano poi come problemi, finché non li hai imparati.", "Сыграйте партию и разберите её. Ваши ошибки будут возвращаться в виде задач, пока вы их не выучите.", "下一盘棋并进行分析。你的错误会变成题目反复出现，直到你掌握为止。", "एक गेम खेलें और उसका विश्लेषण करें। आपकी गलतियाँ पहेलियों के रूप में लौटेंगी, जब तक आप उन्हें सीख न लें।")
add("Najčešća greška", "Most common mistake", "Erreur la plus fréquente", "Häufigster Fehler", "Errore più frequente", "Самая частая ошибка", "最常见的错误", "सबसे आम गलती")
add("Zadaci na tu temu", "Puzzles on this theme", "Problèmes sur ce thème", "Aufgaben zu diesem Thema", "Problemi su questo tema", "Задачи на эту тему", "同主题题目", "इसी विषय की पहेलियाँ")
add("Partije", "Games", "Parties", "Partien", "Partite", "Партии", "对局", "गेम")
add("Obriši partiju", "Delete game", "Supprimer la partie", "Partie löschen", "Elimina la partita", "Удалить партию", "删除对局", "गेम हटाएँ")
add("Analiziraj", "Analyse", "Analyser", "Analysieren", "Analizza", "Разобрать", "分析", "विश्लेषण करें")
add("Figure bez odbrane", "Undefended pieces", "Pièces sans défense", "Ungedeckte Figuren", "Pezzi indifesi", "Фигуры без защиты", "无保护的棋子", "बिना बचाव के मोहरे")
add("Viljuške", "Forks", "Fourchettes", "Gabeln", "Forchette", "Вилки", "双叫", "कांटे")
add("Propuštena figura", "Missed pieces", "Pièces manquées", "Verpasster Figurengewinn", "Pezzi mancati", "Упущенные фигуры", "错过得子", "छूटे हुए मोहरे")
add("Igra u dvoje", "Two players", "Deux joueurs", "Zwei Spieler", "Due giocatori", "Вдвоём", "双人对局", "दो खिलाड़ी")
add("Pobeda", "Win", "Victoire", "Sieg", "Vittoria", "Победа", "胜", "जीत")
add("Poraz", "Loss", "Défaite", "Niederlage", "Sconfitta", "Поражение", "负", "हार")
add("Nerešeno", "Draw", "Nulle", "Unentschieden", "Patta", "Ничья", "和棋", "ड्रॉ")
add("Pobeda belog", "White won", "Victoire des Blancs", "Weiß hat gewonnen", "Vittoria del Bianco", "Победа белых", "白方胜", "सफ़ेद जीता")
add("Pobeda crnog", "Black won", "Victoire des Noirs", "Schwarz hat gewonnen", "Vittoria del Nero", "Победа чёрных", "黑方胜", "काला जीता")
add("U partiji je odigrano %@.", "%@ was played in the game.", "Coup joué dans la partie : %@.", "In der Partie wurde %@ gespielt.", "Nella partita è stato giocato %@.", "В партии было сыграно %@.", "对局中走的是 %@。", "गेम में %@ खेला गया था।")
add("Nađi bolji potez", "Find a better move", "Trouve un meilleur coup", "Finde einen besseren Zug", "Trova una mossa migliore", "Найдите ход лучше", "找出更好的走法", "बेहतर चाल खोजें")
add("Proveravam…", "Checking…", "Vérification…", "Wird geprüft…", "Verifica in corso…", "Проверяю…", "正在检查…", "जाँच हो रही है…")
add("I to je dobar potez. Motor bi igrao %@.", "That is a good move too. The engine would play %@.", "C'est aussi un bon coup. Le moteur jouerait %@.", "Auch das ist ein guter Zug. Die Engine würde %@ spielen.", "Anche questa è una buona mossa. Il motore giocherebbe %@.", "Это тоже хороший ход. Движок сыграл бы %@.", "这也是好棋。引擎会走 %@。", "यह भी अच्छी चाल है। इंजन %@ खेलता।")
add("Tačno: %@.", "Correct: %@.", "Exact : %@.", "Richtig: %@.", "Esatto: %@.", "Верно: %@.", "正确：%@。", "सही: %@।")
add("Dalje", "Next", "Suivant", "Weiter", "Avanti", "Дальше", "继续", "आगे")
add("Gotovo za danas", "Done for today", "Terminé pour aujourd'hui", "Für heute fertig", "Per oggi è tutto", "На сегодня всё", "今天完成了", "आज का काम पूरा")
add("Iz prvog pokušaja: %lld od %lld.", "On the first try: %lld of %lld.", "Du premier coup : %lld sur %lld.", "Beim ersten Versuch: %lld von %lld.", "Al primo tentativo: %lld su %lld.", "С первой попытки: %lld из %lld.", "一次答对：%lld / %lld。", "पहली कोशिश में: %lld / %lld।")
# --- Poznate partije
add("Poznate partije", "Famous games", "Parties célèbres", "Berühmte Partien", "Partite celebri", "Знаменитые партии", "经典名局", "मशहूर बाज़ियाँ")
add("Pogađaj poteze majstora u najlepšim partijama svih vremena.", "Guess the masters' moves in the most beautiful games of all time.", "Devine les coups des maîtres dans les plus belles parties de tous les temps.", "Errate die Züge der Meister in den schönsten Partien aller Zeiten.", "Indovina le mosse dei maestri nelle partite più belle di sempre.", "Угадывай ходы мастеров в самых красивых партиях всех времён.", "在史上最精彩的对局中猜出大师的走法。", "अब तक की सबसे सुंदर बाज़ियों में उस्तादों की चालें पहचानो।")
add_plural("%lld poteza", {"sr": {"one": "%lld potez", "few": "%lld poteza", "other": "%lld poteza"}, "en": {"one": "%lld move", "other": "%lld moves"}, "fr": {"one": "%lld coup", "other": "%lld coups"}, "de": {"one": "%lld Zug", "other": "%lld Züge"}, "it": {"one": "%lld mossa", "other": "%lld mosse"}, "ru": {"one": "%lld ход", "few": "%lld хода", "many": "%lld ходов", "other": "%lld хода"}, "zh-Hans": {"other": "%lld 步"}, "hi": {"one": "%lld चाल", "other": "%lld चालें"}})
add("Pitanje %lld od %lld", "Question %lld of %lld", "Question %lld sur %lld", "Frage %lld von %lld", "Domanda %lld di %lld", "Вопрос %lld из %lld", "第 %lld 题，共 %lld 题", "सवाल %lld / %lld")
add("Šta bi odigrao %@?", "What would %@ play?", "Que jouerait %@ ?", "Was würde %@ spielen?", "Cosa giocherebbe %@?", "Как бы сыграл %@?", "%@会怎么走？", "%@ कौन सी चाल चलते?")
add("Pogođeno iz prve: %lld od %lld", "Right first time: %lld of %lld", "Trouvés du premier coup : %lld sur %lld", "Auf Anhieb gefunden: %lld von %lld", "Indovinate al primo colpo: %lld su %lld", "Угадано сразу: %lld из %lld", "一次猜中：%lld / %lld", "पहली बार में सही: %lld / %lld")
add("I to je dobar potez. U partiji je odigrano %@.", "That is a good move too. The game went %@.", "C'est aussi un bon coup. Dans la partie : %@.", "Auch das ist ein guter Zug. In der Partie kam %@.", "Anche questa è una buona mossa. Nella partita: %@.", "Это тоже хороший ход. В партии было %@.", "这也是好棋。对局中走的是 %@。", "यह भी अच्छी चाल है। गेम में %@ खेला गया।")
add("Igra označena figura.", "The marked piece moves.", "C'est la pièce marquée qui joue.", "Die markierte Figur zieht.", "Muove il pezzo evidenziato.", "Ходит отмеченная фигура.", "走标出的棋子。", "चिह्नित मोहरा चलता है।")
add("Pokaži figuru", "Show the piece", "Montrer la pièce", "Figur zeigen", "Mostra il pezzo", "Показать фигуру", "提示棋子", "मोहरा दिखाओ")
add("Prikaži potez", "Show the move", "Montrer le coup", "Zug zeigen", "Mostra la mossa", "Показать ход", "显示走法", "चाल दिखाओ")
add("Počni", "Start", "Commencer", "Beginnen", "Inizia", "Начать", "开始", "शुरू करो")
add("Igraš belim figurama.", "You play White.", "Tu joues les Blancs.", "Du spielst Weiß.", "Giochi con il Bianco.", "Ты играешь белыми.", "你执白棋。", "तुम्हारे मोहरे सफ़ेद हैं।")
add("Igraš crnim figurama.", "You play Black.", "Tu joues les Noirs.", "Du spielst Schwarz.", "Giochi con il Nero.", "Ты играешь чёрными.", "你执黑棋。", "तुम्हारे मोहरे काले हैं।")
add("Partija se igra sama. Kad tabla stane, odigraj potez umesto majstora.", "The game plays by itself. When the board stops, play the master’s move.", "La partie se joue toute seule. Quand l’échiquier s’arrête, joue le coup du maître.", "Die Partie läuft von selbst. Wenn das Brett anhält, spiel den Zug des Meisters.", "La partita va avanti da sola. Quando la scacchiera si ferma, gioca la mossa del maestro.", "Партия идёт сама. Когда доска остановится, сделай ход за мастера.", "棋局会自动进行。棋盘停下时，请替大师走出那一步。", "बाज़ी अपने आप चलती है। जब बिसात रुके, तो उस्ताद की चाल चलो।")
add("Poznata partija", "A famous game", "Partie célèbre", "Berühmte Partie", "Partita famosa", "Знаменитая партия", "著名对局", "मशहूर बाज़ी")
add("Prvi deo", "Part one", "Première partie", "Erster Teil", "Prima parte", "Первая часть", "第一部分", "पहला भाग")
add("Drugi deo", "Part two", "Deuxième partie", "Zweiter Teil", "Seconda parte", "Вторая часть", "第二部分", "दूसरा भाग")
add("Gledaj partiju", "Watch the game", "Regarde la partie", "Schau der Partie zu", "Guarda la partita", "Смотри партию", "观看棋局", "बाज़ी देखो")
add("Preskoči", "Skip", "Passer", "Überspringen", "Salta", "Пропустить", "跳过", "आगे बढ़ो")
add("Sledeća partija", "Next game", "Partie suivante", "Nächste Partie", "Prossima partita", "Следующая партия", "下一局", "अगली बाज़ी")
add("Pregledaj partiju", "Replay the game", "Revoir la partie", "Partie nachspielen", "Rivedi la partita", "Просмотреть партию", "回看对局", "बाज़ी फिर देखो")

add("Dobij završnicu", "Win the endgame", "Gagne la finale", "Gewinne das Endspiel", "Vinci il finale", "Выиграй эндшпиль", "赢下这个残局", "अंत खेल जीतो")
add("Pozicija je dobijena. Pobedi da završiš korak.", "This position is winning. Win it to complete the step.", "Cette position est gagnante. Gagne-la pour terminer l’étape.", "Diese Stellung ist gewonnen. Gewinne sie, um den Schritt abzuschließen.", "Questa posizione è vinta. Vincila per completare il passo.", "Позиция выиграна. Победи, чтобы завершить шаг.", "这个局面是必胜的。取胜即可完成此步。", "यह स्थिति जीती हुई है। चरण पूरा करने के लिए इसे जीतो।")
add("Ovog puta bez pobede. Pozicija je dobijena, pokušaj ponovo.", "No win this time. The position is winning, so try again.", "Pas de victoire cette fois. La position est gagnante, réessaie.", "Diesmal kein Sieg. Die Stellung ist gewonnen, versuche es noch einmal.", "Niente vittoria questa volta. La posizione è vinta, riprova.", "В этот раз без победы. Позиция выиграна, попробуй ещё раз.", "这次没有取胜。这个局面是必胜的，再试一次吧。", "इस बार जीत नहीं मिली। स्थिति जीती हुई है, फिर कोशिश करो।")


def build():
    entries = {}
    for sr, trans in T.items():
        locs = {"sr": {"stringUnit": {"state": "translated", "value": trans.get("__sr", sr)}}}
        for lang, val in trans.items():
            if lang == "__sr":
                continue
            locs[lang] = {"stringUnit": {"state": "translated", "value": val}}
        entries[sr] = {"extractionState": "manual", "localizations": locs}
    catalog = {"sourceLanguage": "sr", "strings": entries, "version": "1.0"}
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(catalog, f, ensure_ascii=False, indent=2)
    print(f"Wrote {OUT} with {len(entries)} keys × {len(LANGS)+1} languages.")

if __name__ == "__main__":
    build()
