package learning;

import java.util.Map;

import evaluation.EvaluationFeature;
import evaluation.Evaluator;
import evaluation.FeatureExtractor;
import evaluation.FeatureVector;
import model.Board;
import model.PieceColor;
import storage.WeightConfig;
import storage.WeightStore;

public class LearningManager {
    private final Evaluator evaluator;
    private final FeatureExtractor featureExtractor;
    private final WeightUpdater weightUpdater;
    private final WeightStore weightStore;
    private final double alpha;
    private long intelligenceCount;

    public LearningManager(Evaluator evaluator, WeightStore weightStore, WeightConfig weightConfig) {
        this.evaluator = evaluator;
        this.weightStore = weightStore;
        this.alpha = weightConfig.alpha();
        this.intelligenceCount = Math.max(0L, weightConfig.intelligenceCount());
        this.featureExtractor = new FeatureExtractor();
        this.weightUpdater = new WeightUpdater();
    }

    public synchronized void onGameFinished(GameResult gameResult, Board finalBoard, PieceColor learningPerspective) {
        int reward = gameResult.rewardFor(learningPerspective);
        FeatureVector features = featureExtractor.extract(finalBoard, learningPerspective);
        Map<EvaluationFeature, Double> updated = weightUpdater.update(
                evaluator.getWeights(),
                features,
                reward,
                alpha);

        intelligenceCount = updateIntelligenceScore(intelligenceCount, reward);
        evaluator.setWeights(updated);
        weightStore.save(new WeightConfig(alpha, updated, intelligenceCount));
    }

    public synchronized long getIntelligenceCount() {
        return intelligenceCount;
    }

    private long updateIntelligenceScore(long currentScore, int reward) {
        if (reward > 0) {
            return currentScore + 1;
        }
        if (reward < 0) {
            return Math.max(0L, currentScore - 1);
        }
        return currentScore;
    }
}
