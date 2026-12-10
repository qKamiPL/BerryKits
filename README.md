# BerryKits 1.0.0

Plugin na kity dla **Paper 1.21.11** i Java 21. Zestawy tworzysz w grze ze swojego ekwipunku, a gracze odbierają je przez GUI lub komendę.

## Funkcje

- `/kit` — otwiera GUI z kitami.
- `/kit <nazwa>` — odbiera konkretny kit.
- `/kit create <nazwa> [czas]` — tworzy kit z aktualnego ekwipunku, założoną zbroją i przedmiotem w drugiej ręce.
- `/kit delete <nazwa>` — usuwa kit.
- `/kit setcooldown <nazwa> <czas>` — ustawia cooldown.
- `/kit permission <nazwa> <uprawnienie>` — ustawia uprawnienie do kitu.
- `/kit icon <nazwa> <MATERIAL>` — zmienia ikonę kitu w GUI.
- `/kit give <gracz> <nazwa>` — daje kit graczowi bez sprawdzania cooldownu.
- `/kit reload` — przeładowuje konfigurację, kity i cooldowny.
- GUI pokazuje blokadę uprawnienia i pozostały cooldown; obsługuje strony.
- Cooldowny są zapisywane w `cooldowns.yml`, a kity w `kits.yml`.
- Jeśli ekwipunek jest pełny, nadmiarowe przedmioty są upuszczane obok gracza, aby nic nie zginęło.

## Komendy

| Komenda | Opis |
|---|---|
| `/kit` | Otwiera menu |
| `/kit start` | Odbiera kit start |
| `/kit create start 1d` | Tworzy kit start z cooldownem 1 dzień |
| `/kit create vip 12h` | Tworzy kit VIP z cooldownem 12 godzin |
| `/kit setcooldown vip 6h` | Zmienia cooldown |
| `/kit permission vip berrykits.kit.vip` | Ustawia permisję |
| `/kit icon vip DIAMOND` | Ustawia ikonę |
| `/kit give Gracz vip` | Daje kit graczowi |
| `/kit delete vip` | Usuwa kit |

Czas podawaj jako sekundy albo z jednostką `s`, `m`, `h`, `d`, np. `30s`, `15m`, `2h`, `1d`. `0` oznacza brak cooldownu.

## Uprawnienia

| Uprawnienie | Domyślnie | Opis |
|---|---|---|
| `berrykits.use` | Wszyscy | Otwieranie GUI i odbieranie kitów |
| `berrykits.admin` | OP | Zarządzanie kitami |
| `berrykits.bypasscooldown` | OP | Pomijanie cooldownów |
| `berrykits.kit.<nazwa>` | OP | Odbieranie konkretnego kitu |

Przykład LuckPerms:
```
/lp group vip permission set berrykits.kit.vip true
```

## Pierwszy kit

1. Załóż zbroję i włóż do ekwipunku przedmioty, które ma zawierać kit.
2. Wpisz `/kit create start 24h`.
3. Nadaj dostęp np. przez LuckPerms: `/lp group vip permission set berrykits.kit.start true`.
4. Gracze wpisują `/kit` i klikają ikonę kitu.

## Budowanie

GitHub Actions buduje plik `BerryKits-1.0.0.jar` z JDK 21 i Maven. Po udanym buildzie pobierz artifact `BerryKits-1.0.0` z zakładki Actions.

## Instalacja

Wgraj `BerryKits-1.0.0.jar` do folderu `plugins` serwera Paper 1.21.11 i zrestartuj serwer. Nie wrzucaj ZIP-a ze źródłami do `plugins`.
