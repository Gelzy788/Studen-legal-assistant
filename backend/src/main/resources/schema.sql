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
