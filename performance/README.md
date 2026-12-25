# Материалы измерений

[Отчёт](../docs/Report.md) · [Инструкция для демонстрации](../docs/Demo.md)

## Какие версии сравнивались

Измерения в `results/study` взяты из комплекта от 22 декабря 2026 г. Они не были повторно получены после упрощения исходников. `baseline.zip` содержит исходную (до оптимизации) версию с восстановленным файлом сборки без новых зависимостей мониторинга; оригинальный исторический POM не сохранился.

Текущая версия в корневом `src` сохраняет основные оптимизации. После тестов вызовы метрик через события Spring были заменены прямыми вызовами `ParserMetrics`. Удалены также неиспользуемые `countBySourceType`, бин `RestTemplate` и метод `ReviewSource.type()`. `pom.xml` взят из полного комплекта. Параметр sampling в обычных настройках равен 0,1; при тестах использовалось 1,0.

Для восстановления оптимизированных исходников в том виде, в котором они находились в комплекте измерений, предусмотрен [патч](measured-version.patch). Он возвращает изменённые семь Java-файлов, не меняя результаты. Применяйте его **только к отдельной распакованной копии проекта**, из её корня (нужен Git):

```bash
git apply --check performance/measured-version.patch
git apply performance/measured-version.patch
mvn verify
```

Далее используйте параметры JVM и сценарии из [Demo.md](../docs/Demo.md). Даже с восстановленными исходниками измерения могут отличаться из-за окружения, прогрева и фоновой нагрузки. При новом прогоне скрипты сохраняют файлы в `target`, не перезаписывая архивные результаты.

## Первичные данные и отчёты

| Материал | Где находится |
| --- | --- |
| JMeter, основная серия | [Сводка CSV](results/study/jmeter.csv), [6 HTML-отчётов в ZIP](results/study/jmeter-reports.zip) |
| JTL и прогрев | `results/study/before/*.jtl`, `results/study/after/*.jtl` |
| Повторный тест | [CSV](results/study/repeat/jmeter.csv), [JTL до](results/study/repeat/before/answer.jtl), [JTL после](results/study/repeat/after/answer.jtl), [GC](results/study/repeat/gc.csv) |
| Actuator | [health](results/study/after/health.txt), [info](results/study/after/info.txt), [metrics](results/study/after/metrics.txt), [HTTP](results/study/after/metrics-http.server.requests.txt), [HTTP /answer](results/study/after/metrics-http.server.requests-answer.txt) |
| Потоки | [После теста](results/study/after/threaddump.txt), [под нагрузкой](results/study/busy.json) |
| CPU и память | [CPU до](results/study/cpu-before.jpg), [CPU после](results/study/cpu-after.jpg), [Memory Sampler](results/study/memory-after.jpg), [HPROF: таблица классов](results/study/hprof.csv) |
| Сборщик мусора | [Сводка](results/study/gc.csv), [лог до](results/study/before/gc.txt), [лог после](results/study/after/gc.txt) |
| JMH | [CSV](results/study/jmh.csv), [полный вывод](results/study/jmh.txt) |
| Prometheus и Grafana | [Метрики](results/study/after/prometheus.txt), [контроль](results/study/control.txt), [цель](results/study/targets.json), [графики](results/study/grafana.png) |
| Jaeger | [Трассы CSV](results/study/traces.csv), [пример 1 JSON](results/study/jaeger.json), [пример 2 JSON](results/study/jaeger2.json), [журнал этапов](results/study/after/stages.txt) |
| SQL и тесты | [Журнал тестов и EXPLAIN ANALYZE](results/study/tests.txt) |

Для повторной серии в исходном комплекте сохранились первичные JTL чтения `/answer`, журналы GC и итоговая статистика. Первичных JTL `/parse` и `/status` этой серии нет. Полный двоичный HPROF также не входит в комплект; сохранены гистограммы и таблица классов.

Распакуйте архив целиком и откройте `index.html` в папке нужного теста. В `before` лежат отчёты до оптимизации, в `after` — после. В каждой папке есть тесты `parse`, `answer` и `status`. Без декоративных шрифтов некоторые значки могут не отображаться.

Для сверки данных распаковывать архив не нужно. Запустите из корня проекта

```bash
python performance/compare.py performance/results/study/before performance/results/study/after target/check
```

Скрипт создаёт новые сводки в `target/check`. Сохранённые цифры остаются неизменными.
