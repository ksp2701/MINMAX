package evaluation;

import java.util.EnumMap;
import java.util.Map;

import model.Board;
import model.PieceColor;

public class Evaluator {
    private final FeatureExtractor featureExtractor;
    private final EnumMap<EvaluationFeature, Double> weights;

    public Evaluator(Map<EvaluationFeature, Double> initialWeights) {
        this.featureExtractor = new FeatureExtractor();
        this.weights = new EnumMap<>(EvaluationFeature.class);
        this.weights.putAll(defaultWeights());
        if (initialWeights != null) {
            this.weights.putAll(initialWeights);
        }
    }

    public double evaluate(Board board, PieceColor perspective) {
        FeatureVector features = featureExtractor.extract(board, perspective);
        double score = 0.0;
        for (EvaluationFeature feature : EvaluationFeature.values()) {
            score += weightOf(feature) * features.value(feature);
        }
        return score;
    }

    public Map<EvaluationFeature, Double> getWeights() {
        return new EnumMap<>(weights);
    }

    public void setWeights(Map<EvaluationFeature, Double> updatedWeights) {
        weights.clear();
        weights.putAll(defaultWeights());
        if (updatedWeights != null) {
            weights.putAll(updatedWeights);
        }
    }

    private double weightOf(EvaluationFeature feature) {
        return weights.getOrDefault(feature, 0.0);
    }

    public static EnumMap<EvaluationFeature, Double> defaultWeights() {
        EnumMap<EvaluationFeature, Double> defaults = new EnumMap<>(EvaluationFeature.class);
        defaults.put(EvaluationFeature.MATERIAL, 1.0);
        defaults.put(EvaluationFeature.MOBILITY, 0.1);
        defaults.put(EvaluationFeature.KING_SAFETY, 0.2);
        defaults.put(EvaluationFeature.CENTER_CONTROL, 0.1);
        return defaults;
    }
}

