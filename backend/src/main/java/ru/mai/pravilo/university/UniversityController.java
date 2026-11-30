package ru.mai.pravilo.university;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** GET /api/universities → [{code, name}] — список для выбора вуза на фронте. ALL в нём нет. */
@RestController
public class UniversityController {

    /** Элемент списка: код и название для показа (короткое). */
    public record UniversityOption(String code, String name) {
    }

    private final UniversityDirectory directory;

    public UniversityController(UniversityDirectory directory) {
        this.directory = directory;
    }

    @GetMapping("/api/universities")
    public List<UniversityOption> list() {
        return directory.getUniversities().stream()
                .map(u -> new UniversityOption(u.code(), u.shortName()))
                .toList();
    }
}
