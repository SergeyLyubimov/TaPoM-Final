# Демонстрация парсера отзывов

[Отчёт](Report.md) · [Состав измерений и версии](../performance/README.md)

## Показ за пять минут

1. Откройте [презентацию](ReviewParser.pptx) и [сводку JMeter](../performance/results/study/jmeter.csv). Распакуйте [архив отчётов](../performance/results/study/jmeter-reports.zip) целиком. В браузере откройте `before/answer/index.html` и `after/answer/index.html`. В таблице Statistics сравните p95 для `/answer` до и после изменений (57 и 10 мс).
2. Объясните [план H2](../performance/results/study/tests.txt). Раньше в JVM создавалось 8 000 сущностей, теперь максимум 20 на запрос такого размера. Тест проверяет, что для полной страницы достаточно двух SQL-запросов.
3. Откройте [графики Grafana](../performance/results/study/grafana.png) и [метрики](../performance/results/study/control.txt). Покажите 80 успешных задач, 8 000 строк и две контрольные задачи без вставок. Объясните разницу между HTTP 202 и завершением записи.
4. Покажите [Jaeger](../performance/results/study/jaeger2.png). Найдите два сервиса, промежуток до parser.duration и вложенный вызов review-fixture. Сравните с [медленной загрузкой](../performance/results/study/jaeger.png).
5. Завершите [профилем CPU](../performance/results/study/cpu-before.jpg), [памятью](../performance/results/study/memory-after.jpg), [паузами GC](../performance/results/study/gc.csv) и [JMH](../performance/results/study/jmh.csv). Объясните, почему ускорение отдельной партии HTML не гарантирует ускорения всей системы.

## Живой стенд для Windows и Docker Desktop

Все команды выполняются в PowerShell из корня проекта. Понадобятся Maven, JDK 21, Python 3.13, Docker Desktop с Linux-контейнерами и распакованные JMeter 5.6.3 и VisualVM 2.2. В примерах инструменты распакованы в target/run. Укажите свои пути к bin и visualvm.exe. Архив не содержит дистрибутивы инструментов. Параметры окружения действуют только в текущем окне.

### Окно 1. Сборка и источник отзывов

Перед пересборкой остановите JVM, которая использует JAR. На Windows работающий JAR может блокировать repackage. Не запускайте сборку одновременно с JMH. Команда clean удалит содержимое target, включая локально сохранённые результаты.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn -B -ntp verify
docker compose -p tapom -f performance/compose.yaml -f performance/local.yaml up -d --no-deps jaeger prometheus grafana
python -m venv target/fixture-env
& target/fixture-env/Scripts/python.exe -m pip install opentelemetry-exporter-otlp-proto-http==1.38.0
& target/fixture-env/Scripts/python.exe performance/fixture.py
```

Дождитесь BUILD SUCCESS. В этом варианте Compose запускает только наблюдаемость. Prometheus обращается через host.docker.internal к порту 18674. Python слушает 127.0.0.1:18673 и передаёт серверные спаны на 4318. Нужны свободные порты 3000, 4318, 9090, 16686 и 18672–18674.

### Окно 2. Приложение

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
java -Xms128m -Xmx256m -XX:+UseG1GC -XX:ActiveProcessorCount=4 "-Xlog:gc:file=target/demo-gc.txt:timemillis" -jar target/review-parser-1.0.0.jar --app.seed.enabled=false --spring.h2.console.enabled=false --server.address=127.0.0.1 --server.port=18672 --management.server.port=18674 --management.tracing.sampling.probability=1
```

После запуска откройте [health](http://127.0.0.1:18674/actuator/health), [info](http://127.0.0.1:18674/actuator/info), [metrics](http://127.0.0.1:18674/actuator/metrics) и [цели Prometheus](http://127.0.0.1:9090/targets). Для review-parser ожидается UP после нескольких опросов. Не включайте автозаполнение через реальные площадки для нагрузочного теста.

### Окно 3. Нагрузка и трассы

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:PATH = "$pwd\target\run\jm\apache-jmeter-5.6.3\bin;$env:JAVA_HOME\bin;$env:PATH"
python -B performance/jmeter_report.py --local --demo --export
```

Для повторения нагрузки основного замера уберите --demo. Сохранённые результаты относятся к версии на 22 декабря; для точного восстановления её исходников см. [описание версий](../performance/README.md). Перед каждым новым запуском перезапустите только приложение из окна 2, чтобы очистить H2. Скрипт проверяет пустую базу, HTTP-коды, число сохранённых строк, результат фильтра и первую страницу. Результаты пишутся в новый каталог target/run-ДАТА-ВРЕМЯ. Команда --export проверяет связи спанов и выводит ссылку Jaeger. Сгенерированный jaeger.html лишь вспомогательное представление данных API. В презентации использованы скриншоты интерфейса Jaeger.

- [Grafana](http://127.0.0.1:3000/d/reviews/review-parser) открывается в режиме просмотра. Выберите последние 5 минут. Если тест завершился давно, задайте абсолютные границы по timeStamp из JTL. Для сохранения снимка используйте захват страницы браузера. Панели и источник prom загружаются из performance/grafana.
- [Prometheus](http://127.0.0.1:9090/graph) принимает запросы `sum by (outcome) (parser_tasks_total)`, `parser_reviews_saved_total` и `sum by (uri) (rate(http_server_requests_seconds_count[30s]))`. [Сырые данные Actuator](http://127.0.0.1:18674/actuator/prometheus) позволяют сверить имена метрик.
- В [Jaeger](http://127.0.0.1:16686) выберите review-parser и операцию parser.store. После отправки подождите 5–10 с. Откройте трассу и найдите review-fixture. Сопоставьте идентификатор трассы с полем в журнале worker. Для просмотра старых измерений после удаления контейнеров используйте PNG и JSON из performance/results/study.
- [Статус](http://127.0.0.1:18672/status) показывает 8 000 строк. [Страница с фильтрами](http://127.0.0.1:18672/answer?sortBy=rating&direction=desc&minRating=4&source=html&size=20) содержит totalElements 3200. [HTTP по /answer](http://127.0.0.1:18674/actuator/metrics/http.server.requests?tag=uri:/answer) включает также ручные проверки.

После основной серии выполните контроль, не меняющий число строк.

```powershell
Invoke-RestMethod -Method Post -Uri http://127.0.0.1:18672/parse -ContentType application/json -Body '{"urls":["http://127.0.0.1:18673/empty","http://127.0.0.1:18673/missing"]}'
Start-Sleep 2
Invoke-RestMethod http://127.0.0.1:18672/status
(Invoke-WebRequest http://127.0.0.1:18674/actuator/prometheus).Content -split "`n" | Select-String '^parser_tasks_total|^parser_reviews_saved_total'
```

Ожидаются 82 завершённые задачи, 80 success, 1 empty и 1 error. В журнале будет намеренный ответ 404.

## VisualVM и дампы

Оставьте работающим окно 2 и подключите VisualVM из окна 3. Найдите PID приложения через jcmd -l. Для отдельной серии с записью JFR можно вместо окна 2 использовать `.\performance\visualvm.ps1 -VisualVM $vm -Jdk $env:JAVA_HOME` из нового окна с тем же JAVA_HOME. Этот скрипт запускает фоновую JVM и печатает её PID.

```powershell
$vm = "$pwd\target\run\vv\visualvm_22\bin\visualvm.exe"
jcmd -l
$parserId = Read-Host 'PID парсера'
& $vm --jdkhome $env:JAVA_HOME --openpid $parserId
```

В Sampler выберите CPU, включите Hot Spots и отсортируйте Self Time (CPU). При заполненной базе запустите дополнительную серию. После неё сохраните Snapshot и остановите CPU Sampler. Для памяти используйте Memory и Heap histogram, отсортируйте Live Bytes. Не смешивайте эти нагрузочные запросы с основным прогоном.

```powershell
jmeter -n -t performance/answer.jmx -Jport=18672 -Jloops=1000 -j target/profile-jmeter.log
```

Во время нагрузки снимите несколько [дампов потоков](http://127.0.0.1:18674/actuator/threaddump). Для зависшего потока сравните threadState, stackTrace и lockOwnerId. В Threads доступен Thread Dump. После нагрузки в Monitor выберите Heap Dump или используйте команды ниже. Снятие дампа может вызвать полную сборку и повлиять на измерения.

```powershell
jcmd $parserId Thread.print -l > target/threads.txt
jcmd $parserId GC.class_histogram > target/classes.txt
jcmd $parserId GC.heap_dump "target/heap-$(Get-Date -Format yyyyMMdd-HHmmss).hprof"
```

Откройте HPROF через File / Load. В Classes найдите byte[], java.lang.String и org.h2.value.Value[]. Для интересующего экземпляра проверьте References и путь к GC root. Сравнивайте несколько снимков при одинаковой нагрузке. Полные дампы могут содержать данные приложения. Оставляйте их локально.

## Сравнение с исходной версией

В окне 2 остановите текущую JVM сочетанием Ctrl+C. Оставьте локальный источник из окна 1. Архив содержит неизменённые исходники и ресурсы снимка before с восстановленным файлом сборки. Распакуйте один раз в свободный каталог.

```powershell
Expand-Archive performance/baseline.zip target/baseline
mvn -B -ntp -f target/baseline/pom.xml package
java -Xms128m -Xmx256m -XX:+UseG1GC -XX:ActiveProcessorCount=4 "-Xlog:gc:file=target/before-gc.txt:timemillis" -jar target/baseline/target/review-parser-1.0.0.jar --app.seed.enabled=false --spring.h2.console.enabled=false --server.address=127.0.0.1 --server.port=18672
```

В окне 3 выполните `python performance/jmeter_report.py --local --before`. В этой версии нет Actuator, поэтому Prometheus временно покажет DOWN. Для новой версии повторите запуск окна 2 из основного раздела и `python performance/jmeter_report.py --local`. Сравните summary.csv. Для серии из 8 000 чтений добавьте к обеим командам --loops 1000. Для проверки готовых таблиц выполните `python performance/compare.py performance/results/study/before performance/results/study/after target/check`. Не запускайте эти две JVM одновременно на одном порту.

## JMH и завершение работы

Остановите обе локальные программы через Ctrl+C. Фоновую JVM из visualvm.ps1 остановите по выведенному PID, предварительно сверив его через jcmd -l. Закройте VisualVM после сохранения снимков. Следующие команды относятся только к проекту tapom.

```powershell
docker compose -p tapom -f performance/compose.yaml -f performance/local.yaml down
.\performance\benchmark.ps1
```

Сверьте шесть строк ms/op в target/jmh.csv. Не пересобирайте проект до завершения всех 12 запусков JVM. В файле отдельно приведены аллокации и сборки GC.

## Альтернативный запуск в контейнерах

При готовом JAR можно выполнить `docker compose -p tapom -f performance/compose.yaml up -d`. Приложение доступно на 8080, Actuator на 9091. Запускайте `python performance/jmeter_report.py` без --local. Статический Nginx отдаёт ту же страницу внутри сети Compose. Для сквозного серверного спана второго сервиса используйте основной локальный вариант. Для остановки контейнеров выполните `docker compose -p tapom -f performance/compose.yaml down`. Сначала завершайте один вариант стенда и только затем запускайте другой.

