package ru.mai.pravilo.ask;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Острая ситуация по списку app.urgent-words.
 * Фраза срабатывает, если каждое её слово целиком встречается в вопросе (порядок не важен).
 * Сравниваем целые слова, а не подстроки: иначе «суд» сработал бы на «посуда» и «судьба».
 */
@Component
public class UrgentDetector {

    private final List<Set<String>> phrases;

    public UrgentDetector(@Value("${app.urgent-words}") List<String> urgentWords) {
        this.phrases = urgentWords.stream()
                .map(UrgentDetector::words)
                .filter(words -> !words.isEmpty())
                .toList();
    }

    public boolean isUrgent(String question) {
        Set<String> questionWords = words(question);
        return phrases.stream().anyMatch(questionWords::containsAll);
    }

    /** Текст → набор слов в нижнем регистре, «ё» → «е», знаки препинания отбрасываются. */
    static Set<String> words(String text) {
        String normalized = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        return Arrays.stream(normalized.split("[^\\p{L}\\p{N}]+"))
                .filter(word -> !word.isEmpty())
                .collect(Collectors.toSet());
    }
}
