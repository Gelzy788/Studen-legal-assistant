package ru.mai.pravilo.card;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import ru.mai.pravilo.university.UniversityDirectory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * При старте backend читает все *.md из app.cards-dir и записывает карточки в legal_card.
 * Не загружает непроверенные карточки (checked_at = «нужно проверить») и карточки
 * без university или с кодом, которого нет в справочнике вузов (и это не ALL).
 */
@Component
public class CardLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CardLoader.class);
    private static final String NOT_CHECKED = "нужно проверить";

    private static final String UPSERT_SQL = """
            INSERT INTO legal_card
                (id, university, topic, source_id, document, point, url, edition, checked_at,
                 keywords, contacts, quote, summary)
            VALUES
                (:id, :university, :topic, :sourceId, :document, :point, :url, :edition, :checkedAt,
                 :keywords, :contacts, :quote, :summary)
            ON CONFLICT (id) DO UPDATE SET
                university = EXCLUDED.university,
                topic = EXCLUDED.topic,
                source_id = EXCLUDED.source_id,
                document = EXCLUDED.document,
                point = EXCLUDED.point,
                url = EXCLUDED.url,
                edition = EXCLUDED.edition,
                checked_at = EXCLUDED.checked_at,
                keywords = EXCLUDED.keywords,
                contacts = EXCLUDED.contacts,
                quote = EXCLUDED.quote,
                summary = EXCLUDED.summary
            """;

    private final JdbcClient jdbcClient;
    private final Path cardsDir;
    private final UniversityDirectory universities;
    private final CardParser parser = new CardParser();

    public CardLoader(JdbcClient jdbcClient, @Value("${app.cards-dir}") String cardsDir,
                      UniversityDirectory universities) {
        this.jdbcClient = jdbcClient;
        this.cardsDir = Path.of(cardsDir);
        this.universities = universities;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!Files.isDirectory(cardsDir)) {
            log.warn("Папка с карточками не найдена: {}. Загружено 0 карточек", cardsDir.toAbsolutePath());
            return;
        }

        int loaded = 0;
        int skipped = 0;
        for (Path file : listMarkdownFiles()) {
            if (loadOne(file)) {
                loaded++;
            } else {
                skipped++;
            }
        }
        log.info("Загружено {} карточек, пропущено {}", loaded, skipped);
    }

    private List<Path> listMarkdownFiles() throws IOException {
        try (Stream<Path> files = Files.list(cardsDir)) {
            return files.filter(f -> f.getFileName().toString().endsWith(".md")).sorted().toList();
        }
    }

    /** true — карточка записана в БД, false — пропущена (причина в логе). */
    private boolean loadOne(Path file) {
        LegalCard card;
        try {
            card = parser.parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.warn("Пропущена {}: не удалось разобрать ({})", file.getFileName(), e.getMessage());
            return false;
        }

        if (card.id() == null || card.quote() == null) {
            log.warn("Пропущена {}: нет id или раздела «## Цитата»", file.getFileName());
            return false;
        }
        if (card.university() == null) {
            log.warn("Пропущена {}: нет поля university (код вуза или ALL)", card.id());
            deleteFromDb(card.id());
            return false;
        }
        if (!universities.isAllowedCardCode(card.university())) {
            log.warn("Пропущена {}: university = «{}» нет в справочнике app.universities и это не ALL",
                    card.id(), card.university());
            deleteFromDb(card.id());
            return false;
        }
        if (card.checkedAt() == null || card.checkedAt().equalsIgnoreCase(NOT_CHECKED)) {
            log.info("Пропущена {}: checked_at = «{}», цитата не сверена", card.id(), card.checkedAt());
            deleteFromDb(card.id());
            return false;
        }

        jdbcClient.sql(UPSERT_SQL).paramSource(card).update();
        return true;
    }

    /**
     * Если раньше карточка загружалась и уже лежит в БД — убираем её.
     * Иначе старая строка осталась бы в поиске (например, с university = ALL по умолчанию).
     */
    private void deleteFromDb(String id) {
        jdbcClient.sql("DELETE FROM legal_card WHERE id = ?").param(id).update();
    }
}
