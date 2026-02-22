package learning;

import java.util.EnumMap;
import java.util.Map;

import evaluation.EvaluationFeature;
import evaluation.FeatureVector;

public class WeightUpdater {
    public EnumMap<EvaluationFeature, Double> update(
            Map<EvaluationFeature, Double> currentWeights,
            FeatureVector featureVector,
            int reward,
            double alpha) {
        EnumMap<EvaluationFeature, Double> updated = new EnumMap<>(EvaluationFeature.class);
        for (EvaluationFeature feature : EvaluationFeature.values()) {
            double oldWeight = currentWeights.getOrDefault(feature, 0.0);
            double featureValue = normalizeFeature(feature, featureVector.value(feature));
            double newWeight = oldWeight + (alpha * reward * featureValue);
            newWeight = clampWeight(feature, newWeight);
            updated.put(feature, newWeight);
        }
        return updated;
    }

    private double normalizeFeature(EvaluationFeature feature, double rawValue) {
        return switch (feature) {
            case MATERIAL -> rawValue / 1000.0;
            case MOBILITY -> rawValue / 40.0;
            case KING_SAFETY -> rawValue / 8.0;
            case CENTER_CONTROL -> rawValue / 8.0;
        };
    }

    private double clampWeight(EvaluationFeature feature, double value) {
        return switch (feature) {
            case MATERIAL -> clamp(value, 0.1, 25.0);
            case MOBILITY -> clamp(value, -5.0, 5.0);
            case KING_SAFETY -> clamp(value, -5.0, 6.0);
            case CENTER_CONTROL -> clamp(value, -5.0, 5.0);
        };
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
