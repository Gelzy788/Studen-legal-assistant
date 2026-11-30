package ru.mai.pravilo.card;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Разбирает текст карточки: YAML-шапка между строками «---» и тело с разделами «## ...».
 * Берёт только разделы «## Цитата» и «## Пояснение»; остальные разделы пропускает.
 */
public class CardParser {

    private static final String QUOTE_HEADER = "## Цитата";
    private static final String SUMMARY_HEADER = "## Пояснение";

    public LegalCard parse(String text) {
        String normalized = text.replace("\r\n", "\n");
        if (!normalized.startsWith("---\n")) {
            throw new IllegalArgumentException("нет YAML-шапки в начале файла");
        }
        int headerEnd = normalized.indexOf("\n---\n", 4);
        if (headerEnd < 0) {
            throw new IllegalArgumentException("YAML-шапка не закрыта строкой «---»");
        }
        String header = normalized.substring(4, headerEnd);
        String body = normalized.substring(headerEnd + 5);

        // SafeConstructor: только обычные значения (строки, числа, списки), без создания Java-объектов.
        Map<String, Object> yaml = new Yaml(new SafeConstructor(new LoaderOptions())).load(header);

        return new LegalCard(
                asText(yaml.get("id")),
                asText(yaml.get("university")),
                asText(yaml.get("topic")),
                asText(yaml.get("source_id")),
                asText(yaml.get("document")),
                asText(yaml.get("point")),
                asText(yaml.get("url")),
                asText(yaml.get("edition")),
                asText(yaml.get("checked_at")),
                asText(yaml.get("keywords")),
                asText(yaml.get("contacts")),
                section(body, QUOTE_HEADER),
                section(body, SUMMARY_HEADER)
        );
    }

    /** Текст раздела: от его заголовка до следующего заголовка «## » или конца файла. */
    static String section(String body, String title) {
        StringBuilder result = new StringBuilder();
        boolean inside = false;
        for (String line : body.split("\n")) {
            if (line.startsWith("## ")) {
                inside = line.trim().equals(title);
                continue;
            }
            if (inside) {
                result.append(line).append('\n');
            }
        }
        String text = result.toString().trim();
        return text.isEmpty() ? null : text;
    }

    /** YAML-значение → текст: список склеиваем через запятую, дату пишем как 2026-11-30. */
    static String asText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).collect(Collectors.joining(", "));
        }
        if (value instanceof Date date) {
            return date.toInstant().atZone(ZoneOffset.UTC).toLocalDate().toString();
        }
        return value.toString().trim();
    }
}
