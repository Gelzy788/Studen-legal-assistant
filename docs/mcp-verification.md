# Реальный вызов стороннего MCP

## Цель

Проверить возможность взаимодействия ИИ-агента с внешним MCP-сервером и получения информации из официальной технической документации.

## Использованные инструменты

- Агент: OpenCode.
- Модель: DeepSeek V4.1 Flash.
- MCP-сервер: Microsoft Learn.
- Endpoint: [https://learn.microsoft.com/api/mcp](https://learn.microsoft.com/api/mcp).

## Первый вызов MCP

Инструмент: `microsoft_docs_search`.

Поисковый запрос: Azure Database for PostgreSQL backup and restore.

Результат: получено 10 фрагментов официальной документации Microsoft Learn.

## Второй вызов MCP

Инструмент: `microsoft_docs_fetch`.

Получено полное содержимое статьи объёмом около 30 500 символов.

## Найденная статья

Backup and restore in Azure Database for PostgreSQL flexible server.

[https://learn.microsoft.com/azure/postgresql/backup-restore/concepts-backup-restore](https://learn.microsoft.com/azure/postgresql/backup-restore/concepts-backup-restore)

## Полученная информация

- Автоматическое резервное копирование PostgreSQL.
- Хранение резервных копий от 7 до 35 дней.
- Возможность восстановления на определённый момент времени.
- Шифрование резервных копий AES-256.

## Ручная проверка

Дата: 29.11.2026.

- [x] Ссылка открыта вручную в браузере.
- [x] Название статьи совпадает с результатом MCP.
- [x] Полученная информация соответствует официальной документации.

## Скриншоты

![Подключение MCP](screenshots/mcp-call-and-verification.png)

![Результат MCP](screenshots/mcp-result.png)

## Заключение

По отчёту OpenCode выполнены два успешных вызова стороннего MCP-сервера Microsoft Learn. Получена официальная техническая документация. Обычный веб-поиск агентом не использовался.
