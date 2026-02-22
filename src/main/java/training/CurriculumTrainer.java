package training;

import autonomy.AutonomousEngine;
import autonomy.UciMoveCodec;

import java.util.List;

import learning.GameResult;
import learning.GameResultResolver;
import learning.LearningManager;
import model.Board;
import model.Move;

public class CurriculumTrainer {
    private final AutonomousEngine autonomousEngine;
    private final LearningManager learningManager;

    public CurriculumTrainer(
            AutonomousEngine autonomousEngine,
            LearningManager learningManager) {
        this.autonomousEngine = autonomousEngine;
        this.learningManager = learningManager;
    }

    public TrainingSummary train(List<TrainingScenario> scenarios, int episodes) {
        if (episodes <= 0) {
            throw new IllegalArgumentException("episodes must be greater than 0");
        }
        if (scenarios == null || scenarios.isEmpty()) {
            throw new IllegalArgumentException("at least one training scenario is required");
        }

        int wins = 0;
        int losses = 0;
        int draws = 0;
        int games = 0;
        int skipped = 0;

        for (int episode = 1; episode <= episodes; episode++) {
            for (TrainingScenario scenario : scenarios) {
                try {
                    ScenarioOutcome outcome = runSingleScenario(scenario);
                    games++;
                    if (outcome == ScenarioOutcome.WIN) {
                        wins++;
                    } else if (outcome == ScenarioOutcome.LOSS) {
                        losses++;
                    } else {
                        draws++;
                    }
                } catch (IllegalArgumentException ex) {
                    skipped++;
                }
            }
        }

        return new TrainingSummary(episodes, games, wins, losses, draws, skipped);
    }

    private ScenarioOutcome runSingleScenario(TrainingScenario scenario) {
        Board board = new Board();
        board.loadFromFen(scenario.fen());
        StringBuilder movesHistory = new StringBuilder();

        int ply = 0;
        while (ply < scenario.maxPlies()
                && !board.isCheckmate(model.PieceColor.WHITE)
                && !board.isCheckmate(model.PieceColor.BLACK)
                && !board.isStalemate(board.getSideToMove())) {
            Move bestMove = autonomousEngine.chooseMove(board, movesHistory.toString(), false);
            if (bestMove == null) {
                break;
            }
            board.applyMove(bestMove);
            appendMove(movesHistory, bestMove);
            ply++;
        }

        GameResult gameResult = GameResultResolver.resolve(board, ply, scenario.maxPlies());
        learningManager.onGameFinished(gameResult, board, scenario.learningPerspective());

        int reward = gameResult.rewardFor(scenario.learningPerspective());
        if (reward > 0) {
            return ScenarioOutcome.WIN;
        }
        if (reward < 0) {
            return ScenarioOutcome.LOSS;
        }
        return ScenarioOutcome.DRAW;
    }

    private void appendMove(StringBuilder movesHistory, Move move) {
        if (movesHistory.length() > 0) {
            movesHistory.append(' ');
        }
        movesHistory.append(UciMoveCodec.toUci(move));
    }

    private enum ScenarioOutcome {
        WIN,
        LOSS,
        DRAW
    }

    public record TrainingSummary(
            int episodes,
            int games,
            int wins,
            int losses,
            int draws,
            int skippedScenarios) {
    }
}
