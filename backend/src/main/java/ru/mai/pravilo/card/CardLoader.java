package ru.mai.pravilo.card;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * При старте backend читает все *.md из app.cards-dir и записывает карточки в legal_card.
 * Непроверенные карточки (checked_at = «нужно проверить») не загружает.
 */
@Component
public class CardLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CardLoader.class);
    private static final String NOT_CHECKED = "нужно проверить";

    private static final String UPSERT_SQL = """
            INSERT INTO legal_card
                (id, topic, source_id, document, point, url, edition, checked_at,
                 keywords, contacts, quote, summary)
            VALUES
                (:id, :topic, :sourceId, :document, :point, :url, :edition, :checkedAt,
                 :keywords, :contacts, :quote, :summary)
            ON CONFLICT (id) DO UPDATE SET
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
    private final CardParser parser = new CardParser();

    public CardLoader(JdbcClient jdbcClient, @Value("${app.cards-dir}") String cardsDir) {
        this.jdbcClient = jdbcClient;
        this.cardsDir = Path.of(cardsDir);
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
        if (card.checkedAt() == null || card.checkedAt().equalsIgnoreCase(NOT_CHECKED)) {
            log.info("Пропущена {}: checked_at = «{}», цитата не сверена", card.id(), card.checkedAt());
            // Если раньше карточка была проверенной и уже лежит в БД — убираем её.
            jdbcClient.sql("DELETE FROM legal_card WHERE id = ?").param(card.id()).update();
            return false;
        }

        jdbcClient.sql(UPSERT_SQL).paramSource(card).update();
        return true;
    }
}
