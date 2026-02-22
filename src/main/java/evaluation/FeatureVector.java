package evaluation;

public record FeatureVector(
        double material,
        double mobility,
        double kingSafety,
        double centerControl) {

    public double value(EvaluationFeature feature) {
        return switch (feature) {
            case MATERIAL -> material;
            case MOBILITY -> mobility;
            case KING_SAFETY -> kingSafety;
            case CENTER_CONTROL -> centerControl;
        };
    }
}

