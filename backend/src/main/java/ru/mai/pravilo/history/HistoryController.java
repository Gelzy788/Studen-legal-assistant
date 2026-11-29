package ru.mai.pravilo.history;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST API истории вопросов. Публичной записи нет: историю сохраняет серверный код ответов. */
@RestController
@RequestMapping("/api/history")
public class HistoryController {

    private final HistoryService historyService;

    public HistoryController(HistoryService historyService) {
        this.historyService = historyService;
    }

    @GetMapping
    public HistoryPage list(
            @RequestHeader(name = "X-Client-Id", required = false) String clientId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset
    ) {
        return historyService.list(clientId, limit, offset);
    }

    @GetMapping("/{id}")
    public HistoryEntry get(
            @RequestHeader(name = "X-Client-Id", required = false) String clientId,
            @PathVariable String id
    ) {
        return historyService.get(clientId, id);
    }
}
