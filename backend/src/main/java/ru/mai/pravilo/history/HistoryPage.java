package ru.mai.pravilo.history;

import java.util.List;

/** Страница истории: записи и общее количество для пагинации. */
public record HistoryPage(
        List<HistorySummary> items,
        long total,
        int limit,
        int offset
) {
}
