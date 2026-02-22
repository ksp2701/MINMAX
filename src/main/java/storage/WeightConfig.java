package storage;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

import evaluation.EvaluationFeature;
import evaluation.Evaluator;

public record WeightConfig(double alpha, Map<EvaluationFeature, Double> weights, long intelligenceCount) {
    public WeightConfig {
        Objects.requireNonNull(weights, "weights must not be null");
        EnumMap<EvaluationFeature, Double> copy = new EnumMap<>(EvaluationFeature.class);
        copy.putAll(Evaluator.defaultWeights());
        copy.putAll(weights);
        sanitizeWeights(copy);
        weights = Collections.unmodifiableMap(copy);
        if (intelligenceCount < 0) {
            intelligenceCount = 0;
        }
    }

    public static WeightConfig defaults() {
        return new WeightConfig(0.01, Evaluator.defaultWeights(), 0L);
    }

    private static void sanitizeWeights(EnumMap<EvaluationFeature, Double> weights) {
        for (EvaluationFeature feature : EvaluationFeature.values()) {
            double value = weights.getOrDefault(feature, 0.0);
            weights.put(feature, clampByFeature(feature, value));
        }
    }

    private static double clampByFeature(EvaluationFeature feature, double value) {
        return switch (feature) {
            case MATERIAL -> clamp(value, 0.1, 25.0);
            case MOBILITY -> clamp(value, -5.0, 5.0);
            case KING_SAFETY -> clamp(value, -5.0, 6.0);
            case CENTER_CONTROL -> clamp(value, -5.0, 5.0);
        };
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
