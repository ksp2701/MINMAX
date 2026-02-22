package strategy;

import java.util.EnumMap;
import java.util.Map;

import evaluation.EvaluationFeature;

public enum PlayStyle {
    BALANCED(multiplierMap(1.00, 1.00, 1.00, 1.00)),
    AGGRESSIVE(multiplierMap(1.00, 1.35, 0.85, 1.25)),
    SOLID(multiplierMap(1.12, 0.85, 1.40, 0.95)),
    POSITIONAL(multiplierMap(1.05, 1.00, 1.15, 1.30));

    private final EnumMap<EvaluationFeature, Double> multipliers;

    PlayStyle(EnumMap<EvaluationFeature, Double> multipliers) {
        this.multipliers = multipliers;
    }

    public EnumMap<EvaluationFeature, Double> applyTo(Map<EvaluationFeature, Double> baseWeights) {
        EnumMap<EvaluationFeature, Double> adjusted = new EnumMap<>(EvaluationFeature.class);
        for (EvaluationFeature feature : EvaluationFeature.values()) {
            double base = baseWeights.getOrDefault(feature, 0.0);
            double factor = multipliers.getOrDefault(feature, 1.0);
            adjusted.put(feature, base * factor);
        }
        return adjusted;
    }

    public static PlayStyle parseOrDefault(String value, PlayStyle defaultStyle) {
        if (value == null || value.isBlank()) {
            return defaultStyle;
        }
        try {
            return PlayStyle.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Invalid style: " + value + ". Valid values: BALANCED, AGGRESSIVE, SOLID, POSITIONAL",
                    ex);
        }
    }

    private static EnumMap<EvaluationFeature, Double> multiplierMap(
            double material,
            double mobility,
            double kingSafety,
            double centerControl) {
        EnumMap<EvaluationFeature, Double> map = new EnumMap<>(EvaluationFeature.class);
        map.put(EvaluationFeature.MATERIAL, material);
        map.put(EvaluationFeature.MOBILITY, mobility);
        map.put(EvaluationFeature.KING_SAFETY, kingSafety);
        map.put(EvaluationFeature.CENTER_CONTROL, centerControl);
        return map;
    }
}

