-- Схема БД «ПравИИло». Выполняется при каждом старте (spring.sql.init.mode=always),
-- поэтому все объекты создаются идемпотентно через IF NOT EXISTS.

CREATE TABLE IF NOT EXISTS question_history (
    id           UUID PRIMARY KEY,
    client_id    UUID NOT NULL,
    question     TEXT NOT NULL,
    status       VARCHAR(20) NOT NULL,
    answer_text  TEXT NOT NULL,
    disclaimer   TEXT NOT NULL,
    sources      JSONB NOT NULL DEFAULT '[]'::jsonb,
    contacts     JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT question_history_question_not_blank
        CHECK (question ~ '[^[:space:]]'),
    CONSTRAINT question_history_status
        CHECK (status IN ('FOUND', 'NOT_FOUND', 'URGENT')),
    CONSTRAINT question_history_sources_array
        CHECK (jsonb_typeof(sources) = 'array'),
    CONSTRAINT question_history_contacts_array
        CHECK (jsonb_typeof(contacts) = 'array'),
    CONSTRAINT question_history_found_has_source
        CHECK (status <> 'FOUND' OR jsonb_array_length(sources) > 0),
    CONSTRAINT question_history_not_found_has_no_sources
        CHECK (status <> 'NOT_FOUND' OR jsonb_array_length(sources) = 0)
);

CREATE INDEX IF NOT EXISTS idx_question_history_client_created
    ON question_history (client_id, created_at DESC, id DESC);

-- Карточки норм из knowledge/cards/*.md. Заполняет CardLoader при старте (upsert по id).
-- search_vector — полнотекстовый индекс: keywords с весом A (самые важные),
-- цитата, пояснение и название документа — с весом по умолчанию (D).
CREATE TABLE IF NOT EXISTS legal_card (
    id          TEXT PRIMARY KEY,
    topic       TEXT,
    source_id   TEXT,
    document    TEXT,
    point       TEXT,
    url         TEXT,
    edition     TEXT,
    checked_at  TEXT,
    keywords    TEXT,
    contacts    TEXT,
    quote       TEXT,
    summary     TEXT,
    search_vector TSVECTOR GENERATED ALWAYS AS (
        setweight(to_tsvector('russian'::regconfig, coalesce(keywords, '')), 'A')
        || to_tsvector('russian'::regconfig,
               coalesce(quote, '') || ' ' || coalesce(summary, '') || ' ' || coalesce(document, ''))
    ) STORED
);

CREATE INDEX IF NOT EXISTS idx_legal_card_search
    ON legal_card USING GIN (search_vector);

-- Код вуза карточки: MAI, … или ALL для федеральной нормы.
-- Отдельным ALTER, а не в CREATE TABLE: в уже созданной базе (docker volume)
-- CREATE TABLE IF NOT EXISTS ничего не меняет, а ALTER ... IF NOT EXISTS добавит колонку.
-- Старые строки получат ALL, а CardLoader при старте перезапишет их реальным кодом.
ALTER TABLE legal_card ADD COLUMN IF NOT EXISTS university TEXT NOT NULL DEFAULT 'ALL';

CREATE INDEX IF NOT EXISTS idx_legal_card_university
    ON legal_card (university);

-- Вуз, для которого задан вопрос: код из app.universities (MAI, …); NULL — вуз не выбран.
-- Тоже отдельным ALTER: в старых записях истории колонка будет NULL.
ALTER TABLE question_history ADD COLUMN IF NOT EXISTS university TEXT;
