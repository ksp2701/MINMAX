package training;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import model.PieceColor;

public class TrainingScenarioStore {
    private final Path filePath;
    private final List<TrainingScenario> fallbackScenarios;
    private final Gson gson = new Gson();

    public TrainingScenarioStore(Path filePath, List<TrainingScenario> fallbackScenarios) {
        this.filePath = filePath;
        this.fallbackScenarios = List.copyOf(fallbackScenarios);
    }

    public List<TrainingScenario> loadOrDefault() {
        if (!Files.exists(filePath)) {
            return fallbackScenarios;
        }

        try {
            String json = Files.readString(filePath, StandardCharsets.UTF_8);
            PersistedTrainingSet persisted = gson.fromJson(json, PersistedTrainingSet.class);
            List<TrainingScenario> parsed = parsePersistedSet(persisted);
            if (parsed.isEmpty()) {
                return fallbackScenarios;
            }
            return parsed;
        } catch (IOException | JsonSyntaxException | IllegalArgumentException ex) {
            return fallbackScenarios;
        }
    }

    private List<TrainingScenario> parsePersistedSet(PersistedTrainingSet persisted) {
        if (persisted == null || persisted.scenarios == null) {
            return Collections.emptyList();
        }

        List<TrainingScenario> parsed = new ArrayList<>();
        for (PersistedScenario raw : persisted.scenarios) {
            if (raw == null || raw.name == null || raw.name.isBlank() || raw.fen == null || raw.fen.isBlank()) {
                continue;
            }

            PieceColor perspective = parsePerspective(raw.learningPerspective);
            int maxPlies = raw.maxPlies == null || raw.maxPlies <= 0 ? 120 : raw.maxPlies;
            parsed.add(new TrainingScenario(raw.name.trim(), raw.fen.trim(), perspective, maxPlies));
        }

        return parsed;
    }

    private PieceColor parsePerspective(String value) {
        if (value == null || value.isBlank()) {
            return PieceColor.WHITE;
        }
        return PieceColor.valueOf(value.trim().toUpperCase());
    }

    private static final class PersistedTrainingSet {
        private List<PersistedScenario> scenarios;
    }

    private static final class PersistedScenario {
        private String name;
        private String fen;
        private String learningPerspective;
        private Integer maxPlies;
    }
}

