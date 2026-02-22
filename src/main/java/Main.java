import autonomy.AutonomousEngine;
import autonomy.UciMoveCodec;
import engine.AlphaBeta;
import evaluation.Evaluator;
import learning.GameResult;
import learning.GameResultResolver;
import learning.LearningManager;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import model.Board;
import model.Move;
import model.PieceColor;
import opening.OpeningBook;
import platform.lichess.LichessBotConfig;
import platform.lichess.LichessBotRunner;
import storage.WeightConfig;
import storage.WeightStore;
import strategy.PlayStyle;
import training.CurriculumTrainer;
import training.TrainingScenario;
import training.TrainingScenarioStore;
import ui.ChessGUI;

public class Main {
    private static final int SEARCH_DEPTH = 3;
    private static final int MAX_PLIES = 120;
    private static final int DEFAULT_TRAIN_EPISODES = 25;
    private static final String DEFAULT_LICHESS_BASE_URL = "https://lichess.org";
    private static final int DEFAULT_LICHESS_MAX_GAMES = 1;

    public static void main(String[] args) {
        RunOptions options = RunOptions.parse(args);

        if (options.uiMode()) {
            new ChessGUI(options.searchDepth(), options.maxPlies()).launch();
            return;
        }

        WeightStore weightStore = new WeightStore();
        WeightConfig weightConfig = weightStore.loadOrDefault();
        Evaluator evaluator = new Evaluator(weightConfig.weights());
        LearningManager learningManager = new LearningManager(evaluator, weightStore, weightConfig);
        AlphaBeta alphaBeta = new AlphaBeta();
        OpeningBook openingBook = OpeningBook.loadOrDefault(Path.of("storage", "opening_book.json"));
        AutonomousEngine autonomousEngine = new AutonomousEngine(
                alphaBeta,
                evaluator,
                options.searchDepth(),
                options.playStyle(),
                options.useOpeningBook(),
                openingBook);

        if (options.lichessBotMode()) {
            runLichessBot(options, autonomousEngine, learningManager);
            return;
        }

        if (options.trainEndgames() || options.trainOpenings()) {
            runCurriculumTraining(options, autonomousEngine, learningManager);
            return;
        }

        runDefaultSelfPlay(options, autonomousEngine, learningManager);
    }

    private static void runLichessBot(
            RunOptions options,
            AutonomousEngine autonomousEngine,
            LearningManager learningManager) {
        String token = options.lichessToken();
        if (token == null || token.isBlank()) {
            token = System.getenv("LICHESS_BOT_TOKEN");
        }
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException(
                    "Missing Lichess token. Use --lichess-token <token> or set LICHESS_BOT_TOKEN.");
        }

        LichessBotConfig config = new LichessBotConfig(
                token,
                options.lichessBaseUrl(),
                options.lichessMaxConcurrentGames(),
                !options.allowNonStandardChallenges());

        System.out.println("Bot style: " + options.playStyle() + ", openingBook=" + options.useOpeningBook());
        try (LichessBotRunner runner = new LichessBotRunner(config, autonomousEngine, learningManager)) {
            Runtime.getRuntime().addShutdownHook(new Thread(runner::close));
            runner.run();
        }
    }

    private static void runDefaultSelfPlay(
            RunOptions options,
            AutonomousEngine autonomousEngine,
            LearningManager learningManager) {
        Board board = new Board();
        StringBuilder movesHistory = new StringBuilder();

        int ply = 0;
        while (ply < options.maxPlies()
                && !board.isCheckmate(PieceColor.WHITE)
                && !board.isCheckmate(PieceColor.BLACK)
                && !board.isStalemate(board.getSideToMove())) {
            Move bestMove = autonomousEngine.chooseMove(board, movesHistory.toString());
            if (bestMove == null) {
                break;
            }
            board.applyMove(bestMove);
            appendUciMove(movesHistory, bestMove);
            ply++;
        }

        GameResult gameResult = GameResultResolver.resolve(board, ply, options.maxPlies());
        learningManager.onGameFinished(gameResult, board, PieceColor.WHITE);

        System.out.println("MINMAX completed " + ply + " plies.");
        System.out.println("Result: " + gameResult);
        System.out.println("Style: " + options.playStyle() + ", openingBook=" + options.useOpeningBook());
        System.out.println("Intelligence score: " + learningManager.getIntelligenceCount());
        System.out.println("Weights persisted to storage/weights.json");
    }

    private static void runCurriculumTraining(
            RunOptions options,
            AutonomousEngine autonomousEngine,
            LearningManager learningManager) {
        List<TrainingScenario> scenarios = new ArrayList<>();

        if (options.trainEndgames()) {
            TrainingScenarioStore endgameStore = new TrainingScenarioStore(
                    Path.of("storage", "endgames.json"),
                    defaultEndgameScenarios(options.maxPlies()));
            scenarios.addAll(endgameStore.loadOrDefault());
        }

        if (options.trainOpenings()) {
            TrainingScenarioStore openingStore = new TrainingScenarioStore(
                    Path.of("storage", "openings.json"),
                    defaultOpeningScenarios(options.maxPlies()));
            scenarios.addAll(openingStore.loadOrDefault());
        }

        CurriculumTrainer trainer = new CurriculumTrainer(autonomousEngine, learningManager);
        CurriculumTrainer.TrainingSummary summary = trainer.train(scenarios, options.episodes());

        System.out.println("Training complete.");
        System.out.println("Episodes: " + summary.episodes());
        System.out.println("Games: " + summary.games());
        System.out.println("Wins: " + summary.wins());
        System.out.println("Losses: " + summary.losses());
        System.out.println("Draws: " + summary.draws());
        if (summary.skippedScenarios() > 0) {
            System.out.println("Skipped scenarios: " + summary.skippedScenarios());
        }
        System.out.println("Intelligence score: " + learningManager.getIntelligenceCount());
        System.out.println("Weights persisted to storage/weights.json");
    }

    private static void appendUciMove(StringBuilder history, Move move) {
        if (history.length() > 0) {
            history.append(' ');
        }
        history.append(UciMoveCodec.toUci(move));
    }

    private static List<TrainingScenario> defaultEndgameScenarios(int maxPlies) {
        int scenarioMaxPlies = Math.max(40, maxPlies);
        return List.of(
                new TrainingScenario(
                        "King_vs_King_Draw",
                        "4k3/8/8/8/8/8/8/4K3 w - - 0 1",
                        PieceColor.WHITE,
                        scenarioMaxPlies),
                new TrainingScenario(
                        "King_Rook_vs_King",
                        "8/8/4k3/8/8/8/8/6KR w - - 0 1",
                        PieceColor.WHITE,
                        scenarioMaxPlies),
                new TrainingScenario(
                        "King_Queen_vs_King",
                        "8/8/4k3/8/8/8/8/6KQ w - - 0 1",
                        PieceColor.WHITE,
                        scenarioMaxPlies),
                new TrainingScenario(
                        "King_Pawn_vs_King",
                        "8/4k3/8/4P3/3K4/8/8/8 w - - 0 1",
                        PieceColor.WHITE,
                        scenarioMaxPlies));
    }

    private static List<TrainingScenario> defaultOpeningScenarios(int maxPlies) {
        int scenarioMaxPlies = Math.max(80, maxPlies);
        return List.of(
                new TrainingScenario(
                        "Start_Position",
                        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                        PieceColor.WHITE,
                        scenarioMaxPlies),
                new TrainingScenario(
                        "Open_Game_e4_e5",
                        "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq e6 0 2",
                        PieceColor.WHITE,
                        scenarioMaxPlies),
                new TrainingScenario(
                        "Queens_Pawn_d4_d5",
                        "rnbqkbnr/ppp1pppp/8/3p4/3P4/8/PPP1PPPP/RNBQKBNR w KQkq d6 0 2",
                        PieceColor.WHITE,
                        scenarioMaxPlies),
                new TrainingScenario(
                        "English_c4_e5",
                        "rnbqkbnr/pppp1ppp/8/4p3/2P5/8/PP1PPPPP/RNBQKBNR w KQkq e6 0 2",
                        PieceColor.WHITE,
                        scenarioMaxPlies),
                new TrainingScenario(
                        "Sicilian_e4_c5",
                        "rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq c6 0 2",
                        PieceColor.WHITE,
                        scenarioMaxPlies));
    }

    private record RunOptions(
            boolean uiMode,
            boolean lichessBotMode,
            boolean allowNonStandardChallenges,
            boolean trainEndgames,
            boolean trainOpenings,
            PlayStyle playStyle,
            boolean useOpeningBook,
            int episodes,
            int searchDepth,
            int maxPlies,
            String lichessToken,
            String lichessBaseUrl,
            int lichessMaxConcurrentGames) {

        private static RunOptions parse(String[] args) {
            boolean uiMode = false;
            boolean lichessBotMode = false;
            boolean allowNonStandardChallenges = false;
            boolean trainEndgames = false;
            boolean trainOpenings = false;
            PlayStyle playStyle = PlayStyle.BALANCED;
            boolean useOpeningBook = true;
            int episodes = DEFAULT_TRAIN_EPISODES;
            int searchDepth = SEARCH_DEPTH;
            int maxPlies = MAX_PLIES;
            String lichessToken = null;
            String lichessBaseUrl = DEFAULT_LICHESS_BASE_URL;
            int lichessMaxConcurrentGames = DEFAULT_LICHESS_MAX_GAMES;

            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if ("--ui".equalsIgnoreCase(arg) || "ui".equalsIgnoreCase(arg)) {
                    uiMode = true;
                } else if ("--lichess-bot".equalsIgnoreCase(arg)) {
                    lichessBotMode = true;
                } else if ("--allow-nonstandard-challenges".equalsIgnoreCase(arg)) {
                    allowNonStandardChallenges = true;
                } else if ("--train-endgames".equalsIgnoreCase(arg)) {
                    trainEndgames = true;
                } else if ("--train-openings".equalsIgnoreCase(arg)) {
                    trainOpenings = true;
                } else if (arg.startsWith("--style=")) {
                    playStyle = PlayStyle.parseOrDefault(arg.substring("--style=".length()), PlayStyle.BALANCED);
                } else if ("--style".equalsIgnoreCase(arg) && i + 1 < args.length) {
                    playStyle = PlayStyle.parseOrDefault(args[++i], PlayStyle.BALANCED);
                } else if ("--no-opening-book".equalsIgnoreCase(arg)) {
                    useOpeningBook = false;
                } else if ("--opening-book".equalsIgnoreCase(arg)) {
                    useOpeningBook = true;
                } else if (arg.startsWith("--episodes=")) {
                    episodes = parsePositiveInt(arg.substring("--episodes=".length()), "--episodes");
                } else if ("--episodes".equalsIgnoreCase(arg) && i + 1 < args.length) {
                    episodes = parsePositiveInt(args[++i], "--episodes");
                } else if (arg.startsWith("--depth=")) {
                    searchDepth = parsePositiveInt(arg.substring("--depth=".length()), "--depth");
                } else if ("--depth".equalsIgnoreCase(arg) && i + 1 < args.length) {
                    searchDepth = parsePositiveInt(args[++i], "--depth");
                } else if (arg.startsWith("--max-plies=")) {
                    maxPlies = parsePositiveInt(arg.substring("--max-plies=".length()), "--max-plies");
                } else if ("--max-plies".equalsIgnoreCase(arg) && i + 1 < args.length) {
                    maxPlies = parsePositiveInt(args[++i], "--max-plies");
                } else if (arg.startsWith("--lichess-token=")) {
                    lichessToken = parseRequiredText(arg.substring("--lichess-token=".length()), "--lichess-token");
                } else if ("--lichess-token".equalsIgnoreCase(arg) && i + 1 < args.length) {
                    lichessToken = parseRequiredText(args[++i], "--lichess-token");
                } else if (arg.startsWith("--lichess-base-url=")) {
                    lichessBaseUrl = parseRequiredText(arg.substring("--lichess-base-url=".length()), "--lichess-base-url");
                } else if ("--lichess-base-url".equalsIgnoreCase(arg) && i + 1 < args.length) {
                    lichessBaseUrl = parseRequiredText(args[++i], "--lichess-base-url");
                } else if (arg.startsWith("--lichess-max-games=")) {
                    lichessMaxConcurrentGames = parsePositiveInt(
                            arg.substring("--lichess-max-games=".length()),
                            "--lichess-max-games");
                } else if ("--lichess-max-games".equalsIgnoreCase(arg) && i + 1 < args.length) {
                    lichessMaxConcurrentGames = parsePositiveInt(args[++i], "--lichess-max-games");
                }
            }

            return new RunOptions(
                    uiMode,
                    lichessBotMode,
                    allowNonStandardChallenges,
                    trainEndgames,
                    trainOpenings,
                    playStyle,
                    useOpeningBook,
                    episodes,
                    searchDepth,
                    maxPlies,
                    lichessToken,
                    lichessBaseUrl,
                    lichessMaxConcurrentGames);
        }

        private static int parsePositiveInt(String value, String flagName) {
            try {
                int parsed = Integer.parseInt(value);
                if (parsed <= 0) {
                    throw new IllegalArgumentException(flagName + " must be greater than 0");
                }
                return parsed;
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid value for " + flagName + ": " + value, ex);
            }
        }

        private static String parseRequiredText(String value, String flagName) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(flagName + " must not be blank");
            }
            return value.trim();
        }
    }
}
