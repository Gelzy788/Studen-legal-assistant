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

Backend-тесты запускаются в контейнере Maven из корня репозитория (Java и Maven на машине не нужны):

```bash
docker run --rm --network host -v /var/run/docker.sock:/var/run/docker.sock \
  -e DOCKER_API_VERSION=1.44 -v "$PWD/backend":/workspace -v pravilo-m2:/root/.m2 \
  -w /workspace maven:3.9-eclipse-temurin-21 mvn -B -Dapi.version=1.44 test
```

- `DOCKER_API_VERSION=1.44` и `-Dapi.version=1.44` — иначе Testcontainers обращается к Docker по старому API 1.32,
  и новый Docker (минимум API 1.40) его отклоняет.
- `--network host` — иначе Testcontainers не может подключиться к PostgreSQL и Ryuk.

Интеграционные тесты поднимают PostgreSQL 16 в Testcontainers. Если Docker недоступен, они **пропускаются**, а сборка
всё равно `BUILD SUCCESS`.

> **Внимание:** если в выводе `Tests run: ..., Skipped: N` и N > 0 — интеграционные тесты не выполнились,
> зелёная сборка ничего не доказывает. Ожидаемый результат: `Tests run: 19, Failures: 0, Errors: 0, Skipped: 0`.

Frontend-тесты: `cd frontend && npm test` (Vitest).
