package training;

import model.PieceColor;

public record TrainingScenario(
        String name,
        String fen,
        PieceColor learningPerspective,
        int maxPlies) {

    public TrainingScenario {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Scenario name must not be blank");
        }
        if (fen == null || fen.isBlank()) {
            throw new IllegalArgumentException("Scenario FEN must not be blank");
        }
        if (learningPerspective == null) {
            throw new IllegalArgumentException("learningPerspective must not be null");
        }
        if (maxPlies <= 0) {
            throw new IllegalArgumentException("maxPlies must be greater than 0");
        }
    }
}

