package ru.mai.pravilo.ask;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тест без Spring и без БД. Список слов берётся из настоящего application.yml,
 * поэтому тест проверяет и сам детектор, и конфигурацию.
 */
class UrgentDetectorTest {

    private final UrgentDetector detector = new UrgentDetector(urgentWordsFromConfig());

    @Test
    void urgentWhenExpelledTomorrowInAnyWordOrder() {
        assertThat(detector.isUrgent("завтра меня отчислят")).isTrue();
        assertThat(detector.isUrgent("меня завтра отчисляют")).isTrue();
    }

    @Test
    void ordinaryQuestionIsNotUrgent() {
        assertThat(detector.isUrgent("сколько раз можно пересдавать")).isFalse();
    }

    private static List<String> urgentWordsFromConfig() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        String words = yaml.getObject().getProperty("app.urgent-words");
        return Arrays.stream(words.split(",")).map(String::trim).toList();
    }
}
