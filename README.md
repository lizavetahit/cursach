# Shell — двопанельний файловий менеджер (варіант 18, «Total Commander»)

Курсовий проєкт з дисципліни «Технології розроблення програмного забезпечення».
Java 21, Swing, клієнт-серверна архітектура, без сторонніх бібліотек у програмі.

## Можливості
- перегляд файлів і каталогів у двох панелях, перемикання дисків;
- копіювання, переміщення, перейменування, створення каталогу, видалення (з прогресом і скасуванням);
- пошук за мовою запитів (`ext = txt and size > 1mb`);
- обране, журнал операцій, історія пошуку, збереження налаштувань;
- керування мишею (кнопки, контекстне меню, виділення Ctrl/Shift).

## Шаблони проєктування
State (стани панелі), Prototype (клонування вузлів і налаштувань), Factory Method (створення операцій),
Template Method (скелет виконання операції), Interpreter (мова пошукових запитів).

## Запуск
```
scripts\build.bat                       # збірка → папка out
java -cp out ua.kpi.shell.Launcher      # локальний режим
java -cp out ua.kpi.shell.Launcher --server --token <токен> --root <каталог>
java -cp out ua.kpi.shell.Launcher --connect host:5050 --token <токен>
scripts\make-exe.bat                    # Shell.exe через jpackage
```

## Тести
```
scripts\test.bat      # Windows: збірка + модульні тести (JUnit 4, jar-файли в lib/)
./scripts/test.sh     # Linux/macOS
```
Наскрізна перевірка клієнт↔сервер: `ua.kpi.shell.IntegrationCheck`.

## Структура
```
src/main/java/ua/kpi/shell
  common/            JSON, кадри протоколу, моделі
  server/            transport → application → domain → infrastructure
  client/            net, model (State), controller, view (Swing)
src/test/java        модульні тести
docs/screenshots     знімки екрана
```
