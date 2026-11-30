package ru.mai.pravilo.university;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Справочник вузов из application.yml (app.universities).
 * Новый вуз добавляется строкой в application.yml — код менять не нужно.
 * ALL — федеральные нормы: это не вуз, в справочнике его нет, но карточки с ним допустимы.
 */
@Component
@ConfigurationProperties(prefix = "app")
public class UniversityDirectory {

    /** Код федеральных норм: общие для всех вузов карточки. */
    public static final String FEDERAL = "ALL";

    private List<University> universities = List.of();

    public List<University> getUniversities() {
        return universities;
    }

    public void setUniversities(List<University> universities) {
        this.universities = universities;
    }

    /** true — код есть в справочнике. ALL сюда не входит. */
    public boolean contains(String code) {
        return universities.stream().anyMatch(u -> u.code().equals(code));
    }

    /** Вуз по коду из справочника; ALL и неизвестный код — пусто. */
    public Optional<University> find(String code) {
        return universities.stream().filter(u -> u.code().equals(code)).findFirst();
    }

    /** true — такой код можно указать в карточке: вуз из справочника или ALL. */
    public boolean isAllowedCardCode(String code) {
        return FEDERAL.equals(code) || contains(code);
    }
}
