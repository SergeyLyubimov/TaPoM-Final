## Как запустить

Требуется JDK 17+ и Maven (или ./mvnw).

```bash
mvn spring-boot:run
```

Приложение стартует на http://localhost:8080.

---

## Эндпоинты

### 1. Отправить ссылки на парсинг — POST /parse

URL: http://localhost:8080/parse · Content-Type: application/json

```json
{
  "urls": [
    "https://www.wildberries.ru/catalog/211119052/detail.aspx",
    "https://www.wildberries.ru/catalog/10033931/detail.aspx"
  ]
}
```

В консольной команде Windows:

```bash
curl -X POST localhost:8080/parse -H "Content-Type: application/json" -d "{\"urls\":[\"https://www.wildberries.ru/catalog/211119052/detail.aspx\"]}"
```

В Postman:

1. Делаем запрос на http://localhost:8080/parse
2. Переходим в вкладку Body
3. Выбираем raw, потом тип JSON
4. Используем выше сказанный json
5. Нажимаем Send

Ответ 202 Accepted:

```json
{
  "message": "URLs accepted and queued for parsing. Query /answer in a few seconds.",
  "acceptedUrls": ["https://www.wildberries.ru/catalog/211119052/detail.aspx"],
  "queuedTasks": 1
}
```

### 2. Получить результаты — GET /answer

| Параметр | Значения | По умолчанию | Описание |
|---|---|---|---|
| sortBy | rating \| date \| author \| source \| id | id | поле сортировки |
| direction | asc \| desc | asc | направление |
| minRating | 1..5 | — | фильтр: рейтинг ≥ значения |
| source | WILDBERRIES, HTML, … | — | фильтр по источнику |
| page | 0..n | 0 | номер страницы (с нуля) |
| size | 1..n | 20 | размер страницы |

```bash
# реальные отзывы Wildberries, рейтинг >= 4, по рейтингу убыв.
curl "http://localhost:8080/answer?source=WILDBERRIES&minRating=4&sortBy=rating&direction=desc"

# сортировка по дате, вторая страница по 5 штук
curl "http://localhost:8080/answer?sortBy=date&direction=desc&page=1&size=5"
```

Пример ответа:

```json
{
  "totalElements": 10,
  "page": 0, "size": 3, "totalPages": 4,
  "sortBy": "rating", "direction": "desc",
  "content": [
    {
      "id": 2,
      "author": "Людмила",
      "text": "Супер, очень удобные, размеру соответствуют.",
      "rating": 5,
      "reviewDate": "2020-08-02",
      "sourceUrl": "https://www.wildberries.ru/catalog/10033931/detail.aspx",
      "sourceType": "WILDBERRIES",
      "collectedAt": "2026-11-04T06:12:47.28"
    }
  ]
}
```

### 3. Статистика — GET /status

Показывает состояние пула, очереди и исход по каждому URL (сколько отзывов
собрано или что сайт заблокирован):

```json
{
  "totalReviewsSaved": 10,
  "reviewsBySource": { "WILDBERRIES": 10 },
  "poolSize": 3, "activeThreads": 0, "tasksInFlight": 0,
  "urlOutcomes": {
    "https://www.wildberries.ru/catalog/211119052/detail.aspx": "WILDBERRIES: 3 reviews",
    "https://www.wildberries.ru/catalog/10033931/detail.aspx": "WILDBERRIES: 7 reviews",
    "https://www.ozon.ru/product/test-123456/": "no reviews (site empty or bot-protected)"
  }
}
```

### 4. Консоль H2 — GET /h2-console

JDBC URL: jdbc:h2:mem:reviewsdb, User: sa, Password: (пусто), таблица REVIEWS.

---

## Настройки (application.properties)

| Ключ | По умолчанию | Описание |
|---|---|---|
| app.seed.enabled | true | ставить ли реальные WB-ссылки в очередь при старте |
| app.wb.max-reviews | 100 | максимум отзывов, сохраняемых с одного товара Wildberries за запрос |
| server.port | 8080 | порт |
