package ru.mai.pravilo.ask;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import ru.mai.pravilo.history.HistoryEntry;

/** POST /api/ask {question, university} + заголовок X-Client-Id → запись в формате истории (HistoryEntry). */
@RestController
public class AskController {

    private final AskService askService;

    public AskController(AskService askService) {
        this.askService = askService;
    }

    @PostMapping("/api/ask")
    public HistoryEntry ask(
            @RequestHeader(name = "X-Client-Id", required = false) String clientId,
            @RequestBody(required = false) AskRequest request
    ) {
        return askService.ask(clientId, request);
    }
}
