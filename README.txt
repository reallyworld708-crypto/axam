Example HUD (Minecraft 26.2, Fabric)

1. Встанови JDK 25 і IntelliJ IDEA.
2. Відкрий папку examplehud як Gradle-проєкт.
3. Якщо немає gradlew, у папці проєкту виконай:  gradle wrapper --gradle-version 9.5.1
4. Збірка:  ./gradlew build   (jar буде в build/libs)
5. Запуск у грі з IDE:  ./gradlew runClient

Керування в грі:
- Right Shift (змінюється в Controls) відкриває меню.
- Вікно в стилі macOS: зверху пошук по всіх модулях, картки модулів, знизу панель категорій.
- Клік по картці або перемикачу: вмикає/вимикає модуль.
- Повзунки: тягни мишею, або крути колесо над ним для точних кроків по 1%.
- Колесо в іншому місці гортає. Стрілки < > зверху перемикають категорії.
- Червона крапка або Esc закриває меню.

Версії змінюються в gradle.properties. Якщо Gradle скаржиться на версію Loom
чи Fabric API, візьми актуальні на https://fabricmc.net/develop

Шрифт: Inter (assets/examplehud/font/inter.ttf, ліцензія OFL у INTER-LICENSE.txt).
Розмір тексту міняється в assets/examplehud/font/inter.json, поле "size".

Fake Nick (Visuals): міняє твій нік і додає префікс рангу в повідомленнях, які ти отримуєш,
і в самому меню. Це тільки візуально, для тебе: сервер і інші гравці бачать справжній нік.

Нове: Target HUD (Combat), Keystrokes, Potion effects, Clock (Interface). Усе тільки показує інформацію.

Fake Nick: поле Server (Generic, FunTime, HolyWorld, ReallyWorld) міняє список рангів у полі Rank.
Клік по перемикачу: наступний варіант, права кнопка: попередній.
