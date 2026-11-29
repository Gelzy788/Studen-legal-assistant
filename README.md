# Studen-legal-assistant

## «ПравИИло» — API истории вопросов

### Запуск

1. Создать `.env` из `.env.example` и заполнить `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`.
2. Запустить `docker compose up --build`.
3. Проверить: `http://localhost/api/health` → `{"status":"ok"}`.

### История вопросов

Анонимный идентификатор — UUID, созданный в браузере и сохранённый в `localStorage`.
Он передаётся в заголовке `X-Client-Id`; регистрация не нужна.

- `GET /api/history?limit=50&offset=0` — история текущего клиента, новые сверху.
- `GET /api/history/{id}` — одна запись текущего клиента.

Публичного `POST /api/history` нет: история сохраняется серверным методом
`HistoryService.save(...)` после завершённого ответа на вопрос.

Ошибки возвращаются в формате `ProblemDetail` с полем `code`.

### Тесты

```powershell
cd backend
mvn test
```

Интеграционный тест поднимает PostgreSQL 16 в Testcontainers.
Если Docker недоступен, тест пропускается.
