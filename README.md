# Speedcube Timer

Timer do speedcubingu na Androida: oficjalne scramble WCA (TNoodle) dla 17 konkurencji + FTO,
inspekcja i kary jak na zawodach, statystyki (mo3, ao5 … ao1000), import z csTimer i Cubic Timer,
porównanie z oficjalnymi wynikami WCA.

## Jak zbudować i zainstalować (bez instalowania czegokolwiek na komputerze)

### Jednorazowo: wrzucenie projektu na GitHub
1. Załóż darmowe konto na https://github.com i zaloguj się.
2. Kliknij **+** (prawy górny róg) → **New repository**. Nazwa np. `speedcube-timer`.
   Wybierz **Public** (wtedy na telefonie pobierzesz APK bez logowania; przy **Private** trzeba się
   zalogować do GitHuba w przeglądarce telefonu). Zaznacz **Add a README file** i kliknij **Create repository**.
3. W nowym repozytorium: **Add file → Upload files**. Przeciągnij do okna **całą zawartość** rozpakowanego
   folderu `speedcube-timer` (foldery `app`, `core`, `gradle`, `keystore` oraz pliki `build.gradle.kts`,
   `settings.gradle.kts`, `gradle.properties`, `gradlew`, `gradlew.bat`, `.gitignore`).
   Na dole kliknij **Commit changes**.
4. Plik budujący trzeba dodać osobno, bo przeglądarki często pomijają ukryty folder `.github`:
   **Add file → Create new file**, w polu nazwy wpisz dokładnie `.github/workflows/build.yml`,
   wklej zawartość pliku `.github/workflows/build.yml` z tego projektu i kliknij **Commit changes**.

### Za każdym razem: pobranie APK
5. Wejdź w zakładkę **Actions**. Budowanie startuje samo po każdej zmianie (trwa ok. 5–8 minut).
   Zielony znaczek = gotowe, czerwony = błąd (kliknij go i skopiuj treść błędu do Claude'a).
6. Na telefonie otwórz stronę repozytorium → **Releases** (po prawej stronie) → najnowsze wydanie →
   kliknij plik `SpeedcubeTimer-N.apk`.
7. Przy pierwszej instalacji Android zapyta o zgodę na instalowanie z tego źródła (przeglądarka/Pliki) –
   zezwól. Na telefonach Xiaomi/Redmi może pojawić się dodatkowe ostrzeżenie – wybierz „Zainstaluj mimo to”.

Kolejne wersje instalują się „na wierzch” poprzedniej – dane zostają (aplikacja jest zawsze podpisana
tym samym kluczem z folderu `keystore`; nie usuwaj go).

### Pierwsze uruchomienie
- **Ustawienia → Importuj z pliku** – wybierz eksport z csTimer (`cstimer_....txt`) lub kopię Cubic Timer
  (`Backup_....txt`). Przed importem możesz przypisać każdą sesję do konkurencji.
- **Ustawienia → Wyniki oficjalne (WCA)** – wpisz WCA ID i kliknij „Pobierz”.
- **Ustawienia → Zapisz kopię** – kopia zapasowa wszystkich ułożeń (ten format posłuży też do przeniesienia
  danych na przyszłą wersję komputerową).

## Struktura
- `core/` – czysty Kotlin bez Androida: statystyki, import, kopia zapasowa, WCA. Do ponownego użycia w wersji na komputer.
- `app/` – aplikacja Android (Jetpack Compose), baza SQLite, scramble TNoodle.

Scramble: tnoodle-lib 0.20.0 (WCA, GPL-3.0).
