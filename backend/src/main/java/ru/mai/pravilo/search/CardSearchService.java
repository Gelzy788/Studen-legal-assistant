package ru.mai.pravilo.search;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.List;

/** Полнотекстовый поиск карточек legal_card по вопросу студента. */
@Service
public class CardSearchService {

    private static final int MAX_RESULTS = 3;

    /*
     * Почему ИЛИ, а не И.
     * plainto_tsquery('russian', 'Я завалил экзамен, сколько раз его можно пересдать')
     * даёт 'завал' & 'экзамен' & 'скольк' & 'раз' & 'пересда' — карточка нашлась бы,
     * только если в ней есть ВСЕ слова вопроса. Длинный вопрос живыми словами почти
     * никогда так не совпадает, и поиск возвращал бы пусто.
     * Поэтому берём из plainto_tsquery уже нормализованные слова (стоп-слова убраны),
     * заменяем '&' на '|' и снова собираем запрос: подходит карточка хотя бы
     * с одним словом, а ts_rank ставит выше те, где совпало больше слов
     * (и особенно слова из keywords — у них вес A).
     *
     * Собираем через CAST(... AS tsquery), а не to_tsquery('russian', ...):
     * to_tsquery второй раз прогнал бы уже обрезанные основы через стеммер
     * ('общежит' -> 'общеж', 'пересда' -> 'пересд'), и они перестали бы
     * совпадать с search_vector. CAST просто разбирает текст, слова не меняет.
     *
     * Если в вопросе одни стоп-слова («а что если»), запрос получается пустым:
     * numnode(...) = 0, и WHERE отсекает всё — ответ пустой, без ошибки.
     *
     * Вуз: только федеральные нормы (ALL) и карточки выбранного вуза.
     * :university передаётся параметром, не склейкой строк. Если вуз не выбран (null),
     * условие c.university = NULL не выполняется ни для одной строки — остаются только ALL.
     */
    private static final String SEARCH_SQL = """
            WITH q AS (
                SELECT CAST(replace(plainto_tsquery('russian', :question)::text, '&', '|')
                            AS tsquery) AS query
            )
            SELECT c.id, c.university, c.point, round(ts_rank(c.search_vector, q.query)::numeric, 4) AS rank
            FROM legal_card c, q
            WHERE numnode(q.query) > 0
              AND (c.university = 'ALL' OR c.university = :university)
              AND c.search_vector @@ q.query
              AND ts_rank(c.search_vector, q.query) >= :minRank
            ORDER BY rank DESC, c.id
            LIMIT :limit
            """;

    private final JdbcClient jdbcClient;
    private final double minRank;

    public CardSearchService(JdbcClient jdbcClient, @Value("${app.search.min-rank}") double minRank) {
        this.jdbcClient = jdbcClient;
        this.minRank = minRank;
    }

    /**
     * До трёх карточек с наибольшим рангом среди федеральных норм и карточек вуза university.
     * university = null (вуз не выбран) — только федеральные нормы. Пустой вопрос — пустой список.
     */
    public List<CardHit> search(String question, String university) {
        if (question == null || question.isBlank()) {
            return List.of();
        }
        return jdbcClient.sql(SEARCH_SQL)
                .param("question", question)
                .param("university", university)
                .param("minRank", minRank)
                .param("limit", MAX_RESULTS)
                .query(CardHit.class)
                .list();
    }
}
