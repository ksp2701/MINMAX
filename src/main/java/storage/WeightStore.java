package storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import evaluation.EvaluationFeature;
import evaluation.Evaluator;

public class WeightStore {
    private final Path weightsPath;
    private final Gson gson;

    public WeightStore() {
        this(Path.of("storage", "weights.json"));
    }

    public WeightStore(Path weightsPath) {
        this.weightsPath = weightsPath;
        this.gson = new GsonBuilder().setPrettyPrinting().create();
    }

    public WeightConfig loadOrDefault() {
        if (!Files.exists(weightsPath)) {
            return WeightConfig.defaults();
        }

        try {
            String content = Files.readString(weightsPath, StandardCharsets.UTF_8);
            PersistedWeights persisted = gson.fromJson(content, PersistedWeights.class);
            if (persisted == null) {
                return WeightConfig.defaults();
            }
            double alpha = persisted.alpha == null ? 0.01 : persisted.alpha;
            long intelligenceCount = persisted.intelligenceCount == null ? 0L : Math.max(0L, persisted.intelligenceCount);
            EnumMap<EvaluationFeature, Double> weights = new EnumMap<>(EvaluationFeature.class);
            weights.putAll(Evaluator.defaultWeights());
            if (persisted.weights != null) {
                for (Map.Entry<String, Double> entry : persisted.weights.entrySet()) {
                    try {
                        EvaluationFeature feature = EvaluationFeature.valueOf(entry.getKey());
                        weights.put(feature, entry.getValue());
                    } catch (IllegalArgumentException ignored) {
                        // Ignore unknown features so old/new file versions remain compatible.
                    }
                }
            }
            return new WeightConfig(alpha, weights, intelligenceCount);
        } catch (IOException | JsonSyntaxException ex) {
            return WeightConfig.defaults();
        }
    }

    public void save(WeightConfig config) {
        PersistedWeights persisted = new PersistedWeights();
        persisted.alpha = config.alpha();
        persisted.intelligenceCount = config.intelligenceCount();
        persisted.weights = new HashMap<>();
        for (Map.Entry<EvaluationFeature, Double> entry : config.weights().entrySet()) {
            persisted.weights.put(entry.getKey().name(), entry.getValue());
        }

        try {
            if (weightsPath.getParent() != null) {
                Files.createDirectories(weightsPath.getParent());
            }
            Files.writeString(
                    weightsPath,
                    gson.toJson(persisted),
                    StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist weight file: " + weightsPath, ex);
        }
    }

    private static final class PersistedWeights {
        private Double alpha;
        private Long intelligenceCount;
        private Map<String, Double> weights;
    }
}
