package ru.mai.pravilo.search;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Раздельность вузов (spec.md, QA-07) на реальном PostgreSQL 16 из Testcontainers.
 * Вымышленный вуз DEMO подключается только данными: строкой в справочнике (свойства ниже)
 * и карточками из src/test/resources/university-cards — код приложения для него не меняется.
 * Без Docker тест пропускается, а не падает.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class UniversitySeparationIntegrationTest {

    private static final String QUESTION = "Сколько раз можно пересдать экзамен? пересдача";

    @Container
    static PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.cards-dir",
                () -> Path.of("src/test/resources/university-cards").toAbsolutePath().toString());
        // Справочник для теста: MAI и вымышленный DEMO. Список заменяет app.universities целиком.
        registry.add("app.universities[0].code", () -> "MAI");
        registry.add("app.universities[0].short-name", () -> "МАИ");
        registry.add("app.universities[0].full-name", () -> "Московский авиационный институт");
        registry.add("app.universities[1].code", () -> "DEMO");
        registry.add("app.universities[1].short-name", () -> "Демо");
        registry.add("app.universities[1].full-name", () -> "Вымышленный вуз для теста");
    }

    @Autowired
    private CardSearchService searchService;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void maiSearchHasNoDemoCards() {
        List<CardHit> hits = searchService.search(QUESTION, "MAI");

        assertThat(hits).extracting(CardHit::id).contains("mai-01", "fed-01");
        assertThat(hits).extracting(CardHit::university).containsOnly("MAI", "ALL");
        assertThat(hits).extracting(CardHit::id).noneMatch(id -> id.startsWith("demo-"));
    }

    @Test
    void demoSearchHasNoMaiCards() {
        List<CardHit> hits = searchService.search(QUESTION, "DEMO");

        assertThat(hits).extracting(CardHit::id).contains("demo-01", "fed-01");
        assertThat(hits).extracting(CardHit::university).containsOnly("DEMO", "ALL");
        assertThat(hits).extracting(CardHit::id).noneMatch(id -> id.startsWith("mai-"));
    }

    @Test
    void noUniversityMeansOnlyFederal() {
        List<CardHit> hits = searchService.search(QUESTION, null);

        assertThat(hits).extracting(CardHit::id).containsExactly("fed-01");
        assertThat(hits).extracting(CardHit::university).containsOnly("ALL");
    }

    @Test
    void searchEndpointFiltersByUniversity() throws Exception {
        mockMvc.perform(get("/api/search").param("q", QUESTION).param("university", "MAI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.university == 'DEMO')]").isEmpty())
                .andExpect(jsonPath("$[?(@.id == 'mai-01')]").isNotEmpty());

        mockMvc.perform(get("/api/search").param("q", QUESTION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("fed-01"))
                .andExpect(jsonPath("$[0].university").value("ALL"));
    }

    @Test
    void universitiesEndpointListsDirectoryWithoutAll() throws Exception {
        mockMvc.perform(get("/api/universities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].code").value("MAI"))
                .andExpect(jsonPath("$[0].name").value("МАИ"))
                .andExpect(jsonPath("$[1].code").value("DEMO"))
                .andExpect(jsonPath("$[?(@.code == 'ALL')]").isEmpty());
    }

    @Test
    void cardsWithoutOrWithUnknownUniversityAreSkipped() {
        List<String> ids = jdbcClient.sql("SELECT id FROM legal_card ORDER BY id")
                .query(String.class)
                .list();

        assertThat(ids).containsExactly("demo-01", "demo-02", "fed-01", "mai-01");
    }
}
