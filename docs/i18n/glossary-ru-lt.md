# Russian and Lithuanian glossary

Use these terms in every new or changed string so the app reads as one voice. The Russian column
follows the words upstream already uses in `values-ru/strings.xml`. Keep product and service names
as written (Nuvio, Trakt, Simkl, WeTrakr, MDBList, TMDB, IMDb, Real-Debrid, TorBox, Premiumize,
Go3, Plex, Jellyfin, Emby, Discord, YouTube, Android TV, LG webOS, libmpv, HDR, 4K).

| English | Russian | Lithuanian |
|---|---|---|
| Home | Главная | Pradžia |
| Search | Поиск | Paieška |
| Library | Библиотека | Biblioteka |
| Settings | Настройки | Nustatymai |
| Profile | Профиль | Profilis |
| Account | Аккаунт | Paskyra |
| Addon / Addons | Аддон / Аддоны | Priedas / Priedai |
| Plugin / Plugins | Плагин / Плагины | Įskiepis / Įskiepiai |
| Catalog | Каталог | Katalogas |
| Collection | Коллекция | Kolekcija |
| Folder | Папка | Aplankas |
| Row (Home) | Строка | Eilutė |
| Continue watching | Продолжить просмотр | Žiūrėti toliau |
| Up next | Далее | Toliau |
| Watchlist | Список наблюдения | Norimų žiūrėti sąrašas |
| Favorites | Избранное | Mėgstami |
| History | История | Istorija |
| Calendar | Календарь | Kalendorius |
| Movies / Shows | Фильмы / Сериалы | Filmai / Serialai |
| Season / Episode | Сезон / Эпизод | Sezonas / Serija |
| Trailer | Трейлер | Anonsas |
| Cast | В ролях | Vaidina |
| More like this | Больше подобного | Panašūs |
| Sources | Источники | Šaltiniai |
| Stream / Streams | Поток / Потоки | Srautas / Srautai |
| Quality | Качество | Kokybė |
| Subtitles | Субтитры | Subtitrai |
| Audio | Аудио | Garsas |
| Player | Проигрыватель | Grotuvas |
| Playback | Воспроизведение | Atkūrimas |
| Play / Resume | Воспроизвести / Продолжить | Leisti / Tęsti |
| Watched | Просмотрено | Žiūrėta |
| Downloads | Загрузки | Atsisiuntimai |
| Cloud library | Облачная библиотека | Debesies biblioteka |
| Watch party | Совместный просмотр | Bendra peržiūra |
| Continue on TV | Продолжить на ТВ | Tęsti televizoriuje |
| Sign in / Sign out | Войти / Выйти | Prisijungti / Atsijungti |
| Appearance | Внешний вид | Išvaizda |
| Poster | Постер | Plakatas |
| Backdrop | Фон | Fonas |
| Rating / Ratings | Рейтинг / Рейтинги | Įvertinimas / Įvertinimai |
| Reviews | Отзывы | Atsiliepimai |

## Style

- Russian: polite "вы" lowercase in running text, imperative buttons (Сохранить, Отмена).
- Lithuanian: polite plural imperative (Išsaugokite) in sentences, infinitive on buttons (Išsaugoti, Atšaukti).
- Plurals: both languages need `one`, `few`, `many` and `other`. Lithuanian `few` covers 2–9 (except 12–19), `many` is fractions.
- Keep every `%1$s` / `%1$d` placeholder, single `%`, no `;` in English (the hook and `scripts/i18n/check-locales.py` check it).
- Short labels (rail, chips, player buttons) must stay about as long as the English: prefer the shorter synonym.
- Russian keys this fork adds go in `values-ru/strings_nuvio_*.xml`, never in upstream's `values-ru/strings.xml`.
- Season/episode codes stay S1 E2 in both languages (upstream Russian does the same).
