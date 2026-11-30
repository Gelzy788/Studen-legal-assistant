package ru.mai.pravilo.search;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Отладочный эндпоинт: GET /api/search?q=...&university=MAI → [{id, university, point, rank}]. Нужен, чтобы подбирать keywords и порог. */
@RestController
public class SearchController {

    private final CardSearchService searchService;

    public SearchController(CardSearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/api/search")
    public List<CardHit> search(@RequestParam(defaultValue = "") String q,
                                @RequestParam(required = false) String university) {
        // Пустой ?university= считаем «вуз не выбран».
        String code = university == null || university.isBlank() ? null : university.trim();
        return searchService.search(q, code);
    }
}
