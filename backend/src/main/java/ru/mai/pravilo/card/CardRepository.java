package ru.mai.pravilo.card;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Чтение полных карточек из legal_card по id (после того как поиск вернул только id). */
@Repository
public class CardRepository {

    private static final String SELECT_BY_IDS_SQL = """
            SELECT id, university, topic, source_id, document, point, url, edition, checked_at,
                   keywords, contacts, quote, summary
            FROM legal_card
            WHERE id IN (:ids)
            """;

    private final JdbcClient jdbcClient;

    public CardRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** Карточки с указанными id; порядок в результате — как в ids. Несуществующие id пропускаются. */
    public List<LegalCard> findByIds(Collection<String> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<LegalCard> cards = jdbcClient.sql(SELECT_BY_IDS_SQL)
                .param("ids", ids)
                .query(LegalCard.class)
                .list();
        return ids.stream()
                .flatMap(id -> cards.stream().filter(card -> card.id().equals(id)))
                .toList();
    }
}
