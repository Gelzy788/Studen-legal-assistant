package ru.mai.pravilo.card;

/** Одна карточка нормы из knowledge/cards/*.md — ровно то, что хранится в таблице legal_card. */
public record LegalCard(
        String id,
        String university,
        String topic,
        String sourceId,
        String document,
        String point,
        String url,
        String edition,
        String checkedAt,
        String keywords,
        String contacts,
        String quote,
        String summary
) {
}
