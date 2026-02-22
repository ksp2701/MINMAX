package platform.lichess;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class LichessApiClient {
    private final LichessBotConfig config;
    private final HttpClient httpClient;

    public LichessApiClient(LichessBotConfig config) {
        this.config = config;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .build();
    }

    public String fetchAccountId() {
        HttpRequest request = requestBuilder("/api/account")
                .GET()
                .build();
        HttpResponse<String> response = sendText(request);
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Failed to fetch Lichess account. HTTP " + response.statusCode() + ": " + response.body());
        }

        try {
            JsonObject object = JsonParser.parseString(response.body()).getAsJsonObject();
            if (!object.has("id")) {
                throw new IllegalStateException("Missing account id in /api/account response");
            }
            return object.get("id").getAsString();
        } catch (JsonSyntaxException ex) {
            throw new IllegalStateException("Invalid JSON from /api/account: " + response.body(), ex);
        }
    }

    public InputStream openEventStream() {
        HttpRequest request = requestBuilder("/api/stream/event")
                .GET()
                .timeout(Duration.ofMinutes(10))
                .build();
        return sendStream(request, "event stream");
    }

    public InputStream openGameStream(String gameId) {
        HttpRequest request = requestBuilder("/api/bot/game/stream/" + urlEncode(gameId))
                .GET()
                .timeout(Duration.ofMinutes(10))
                .build();
        return sendStream(request, "game stream");
    }

    public boolean acceptChallenge(String challengeId) {
        HttpRequest request = requestBuilder("/api/challenge/" + urlEncode(challengeId) + "/accept")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = sendText(request);
        return isSuccess(response.statusCode());
    }

    public boolean declineChallenge(String challengeId, String reason) {
        String path = "/api/challenge/" + urlEncode(challengeId) + "/decline";
        if (reason != null && !reason.isBlank()) {
            path += "?reason=" + urlEncode(reason);
        }
        HttpRequest request = requestBuilder(path)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = sendText(request);
        return isSuccess(response.statusCode());
    }

    public boolean makeMove(String gameId, String moveUci) {
        HttpRequest request = requestBuilder("/api/bot/game/" + urlEncode(gameId) + "/move/" + urlEncode(moveUci))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = sendText(request);
        return isSuccess(response.statusCode());
    }

    private InputStream sendStream(HttpRequest request, String operation) {
        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                String body = "";
                try {
                    body = new String(response.body().readAllBytes(), StandardCharsets.UTF_8);
                } catch (IOException ignored) {
                }
                throw new IllegalStateException(
                        "Failed to open " + operation + ". HTTP " + response.statusCode() + ": " + body);
            }
            return response.body();
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("HTTP error while opening " + operation, ex);
        }
    }

    private HttpResponse<String> sendText(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("HTTP request failed: " + request.uri(), ex);
        }
    }

    private HttpRequest.Builder requestBuilder(String path) {
        return HttpRequest.newBuilder(URI.create(config.normalizedBaseUrl() + path))
                .header("Authorization", "Bearer " + config.token().trim())
                .header("Accept", "application/x-ndjson,application/json");
    }

    private boolean isSuccess(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}

