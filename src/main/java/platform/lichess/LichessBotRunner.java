package platform.lichess;

import autonomy.AutonomousEngine;
import autonomy.UciMoveCodec;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import learning.GameResult;
import learning.LearningManager;
import model.Board;
import model.PieceColor;

public class LichessBotRunner implements AutoCloseable {
    private static final long RECONNECT_DELAY_MS = 2_000L;

    private final LichessBotConfig config;
    private final LichessApiClient apiClient;
    private final AutonomousEngine autonomousEngine;
    private final LearningManager learningManager;
    private final ExecutorService gameExecutor;
    private final Set<String> activeGames;
    private final Object engineLock = new Object();

    private volatile boolean running = true;
    private volatile String botAccountId;

    public LichessBotRunner(
            LichessBotConfig config,
            AutonomousEngine autonomousEngine,
            LearningManager learningManager) {
        this.config = config;
        this.apiClient = new LichessApiClient(config);
        this.autonomousEngine = autonomousEngine;
        this.learningManager = learningManager;
        this.gameExecutor = Executors.newFixedThreadPool(config.maxConcurrentGames());
        this.activeGames = ConcurrentHashMap.newKeySet();
    }

    public void run() {
        botAccountId = apiClient.fetchAccountId();
        System.out.println("Lichess bot account: " + botAccountId);
        System.out.println("Connecting to " + config.normalizedBaseUrl());

        while (running && !Thread.currentThread().isInterrupted()) {
            try (InputStream stream = apiClient.openEventStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while (running && (line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        handleEventLine(line);
                    }
                }
                if (running) {
                    System.out.println("Lichess event stream closed. Reconnecting...");
                }
            } catch (Exception ex) {
                if (running) {
                    System.out.println("Lichess event stream error: " + ex.getMessage());
                }
            }
            sleepQuietly(RECONNECT_DELAY_MS);
        }
    }

    @Override
    public void close() {
        running = false;
        gameExecutor.shutdownNow();
        try {
            gameExecutor.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private void handleEventLine(String line) {
        JsonObject event = parseObject(line);
        if (event == null) {
            return;
        }

        String type = getString(event, "type", "");
        if ("challenge".equals(type)) {
            JsonObject challenge = getObject(event, "challenge");
            if (challenge != null) {
                handleChallenge(challenge);
            }
            return;
        }

        if ("gameStart".equals(type)) {
            JsonObject game = getObject(event, "game");
            if (game != null) {
                String gameId = getString(game, "id", "");
                if (!gameId.isBlank()) {
                    startGameLoop(gameId);
                }
            }
        }
    }

    private void handleChallenge(JsonObject challenge) {
        String challengeId = getString(challenge, "id", "");
        if (challengeId.isBlank()) {
            return;
        }

        JsonObject variant = getObject(challenge, "variant");
        String variantKey = variant == null ? "" : getString(variant, "key", "");

        if (config.acceptOnlyStandard() && !"standard".equalsIgnoreCase(variantKey)) {
            boolean declined = apiClient.declineChallenge(challengeId, "standard");
            System.out.println("Challenge " + challengeId + " declined (variant=" + variantKey + ", ok=" + declined + ")");
            return;
        }

        if (activeGames.size() >= config.maxConcurrentGames()) {
            boolean declined = apiClient.declineChallenge(challengeId, "later");
            System.out.println("Challenge " + challengeId + " declined (busy, ok=" + declined + ")");
            return;
        }

        boolean accepted = apiClient.acceptChallenge(challengeId);
        System.out.println("Challenge " + challengeId + " accepted=" + accepted);
    }

    private void startGameLoop(String gameId) {
        if (!activeGames.add(gameId)) {
            return;
        }
        gameExecutor.submit(() -> {
            try {
                playGame(gameId);
            } finally {
                activeGames.remove(gameId);
            }
        });
    }

    private void playGame(String gameId) {
        String initialFen = "startpos";
        String moves = "";
        String status = "started";
        String winner = null;
        PieceColor botColor = null;
        int lastAttemptPly = -1;

        try (InputStream stream = apiClient.openGameStream(gameId);
             BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while (running && (line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                JsonObject event = parseObject(line);
                if (event == null) {
                    continue;
                }

                String type = getString(event, "type", "");
                if ("gameFull".equals(type)) {
                    initialFen = getString(event, "initialFen", "startpos");
                    botColor = detectBotColor(event);
                    JsonObject state = getObject(event, "state");
                    if (state != null) {
                        moves = getString(state, "moves", "");
                        status = getString(state, "status", "started");
                        winner = getOptionalString(state, "winner");
                    }
                } else if ("gameState".equals(type)) {
                    moves = getString(event, "moves", "");
                    status = getString(event, "status", "started");
                    winner = getOptionalString(event, "winner");
                }

                lastAttemptPly = maybePlayMove(gameId, initialFen, moves, status, botColor, lastAttemptPly);
                if (!isOngoing(status)) {
                    break;
                }
            }
        } catch (Exception ex) {
            System.out.println("[" + gameId + "] stream error: " + ex.getMessage());
        }

        maybeLearnFromGame(gameId, initialFen, moves, status, winner, botColor);
        System.out.println("[" + gameId + "] ended with status=" + status);
    }

    private int maybePlayMove(
            String gameId,
            String initialFen,
            String moves,
            String status,
            PieceColor botColor,
            int lastAttemptPly) {
        if (botColor == null || !isOngoing(status)) {
            return lastAttemptPly;
        }

        Board board;
        try {
            board = autonomousEngine.rebuildBoard(initialFen, moves);
        } catch (IllegalArgumentException ex) {
            System.out.println("[" + gameId + "] invalid board state: " + ex.getMessage());
            return lastAttemptPly;
        }

        int ply = UciMoveCodec.plyCount(moves);
        if (board.getSideToMove() != botColor || ply == lastAttemptPly) {
            return lastAttemptPly;
        }

        String moveUci;
        synchronized (engineLock) {
            moveUci = autonomousEngine.chooseMoveUci(initialFen, moves);
        }
        if (moveUci == null) {
            return ply;
        }

        boolean sent = apiClient.makeMove(gameId, moveUci);
        if (sent) {
            System.out.println("[" + gameId + "] played " + moveUci);
            return ply;
        }
        System.out.println("[" + gameId + "] move rejected: " + moveUci);
        return lastAttemptPly;
    }

    private void maybeLearnFromGame(
            String gameId,
            String initialFen,
            String moves,
            String status,
            String winner,
            PieceColor botColor) {
        if (botColor == null || isOngoing(status) || "aborted".equalsIgnoreCase(status)) {
            return;
        }

        GameResult result = mapResult(winner);
        try {
            Board finalBoard = autonomousEngine.rebuildBoard(initialFen, moves);
            synchronized (engineLock) {
                learningManager.onGameFinished(result, finalBoard, botColor);
            }
            System.out.println("[" + gameId + "] learning saved; intelligenceScore=" + learningManager.getIntelligenceCount());
        } catch (Exception ex) {
            System.out.println("[" + gameId + "] learning failed: " + ex.getMessage());
        }
    }

    private PieceColor detectBotColor(JsonObject gameFull) {
        JsonObject white = getObject(gameFull, "white");
        JsonObject black = getObject(gameFull, "black");
        String whiteId = white == null ? "" : getString(white, "id", "");
        String blackId = black == null ? "" : getString(black, "id", "");
        if (botAccountId != null && botAccountId.equalsIgnoreCase(whiteId)) {
            return PieceColor.WHITE;
        }
        if (botAccountId != null && botAccountId.equalsIgnoreCase(blackId)) {
            return PieceColor.BLACK;
        }
        return null;
    }

    private GameResult mapResult(String winner) {
        if ("white".equalsIgnoreCase(winner)) {
            return GameResult.WHITE_WIN;
        }
        if ("black".equalsIgnoreCase(winner)) {
            return GameResult.BLACK_WIN;
        }
        return GameResult.DRAW;
    }

    private boolean isOngoing(String status) {
        return status == null
                || status.isBlank()
                || "started".equalsIgnoreCase(status)
                || "created".equalsIgnoreCase(status);
    }

    private JsonObject parseObject(String json) {
        try {
            JsonElement element = JsonParser.parseString(json);
            if (element.isJsonObject()) {
                return element.getAsJsonObject();
            }
        } catch (JsonSyntaxException ignored) {
        }
        return null;
    }

    private JsonObject getObject(JsonObject source, String key) {
        if (source == null || !source.has(key) || source.get(key).isJsonNull()) {
            return null;
        }
        JsonElement element = source.get(key);
        return element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private String getString(JsonObject source, String key, String defaultValue) {
        if (source == null || !source.has(key) || source.get(key).isJsonNull()) {
            return defaultValue;
        }
        try {
            return source.get(key).getAsString();
        } catch (UnsupportedOperationException ex) {
            return defaultValue;
        }
    }

    private String getOptionalString(JsonObject source, String key) {
        String value = getString(source, key, null);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
