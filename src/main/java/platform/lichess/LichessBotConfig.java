package platform.lichess;

public record LichessBotConfig(
        String token,
        String baseUrl,
        int maxConcurrentGames,
        boolean acceptOnlyStandard) {

    public LichessBotConfig {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("token must not be blank");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl must not be blank");
        }
        if (maxConcurrentGames <= 0) {
            throw new IllegalArgumentException("maxConcurrentGames must be greater than 0");
        }
    }

    public String normalizedBaseUrl() {
        String trimmed = baseUrl.trim();
        if (trimmed.endsWith("/")) {
            return trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}

