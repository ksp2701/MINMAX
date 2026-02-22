package engine;

import java.util.List;

import evaluation.Evaluator;
import model.Board;
import model.Move;
import model.PieceColor;

public class AlphaBeta {
    private static final double MATE_SCORE = 1_000_000.0;

    public SearchResult findBestMove(Board board, int depth, PieceColor maximizingColor, Evaluator evaluator) {
        List<Move> legalMoves = MoveOrdering.order(board, board.generateLegalMoves(board.getSideToMove()));
        if (legalMoves.isEmpty()) {
            return new SearchResult(null, evaluateTerminalOrHeuristic(board, maximizingColor, evaluator, depth));
        }

        boolean maximizing = board.getSideToMove() == maximizingColor;
        double bestScore = maximizing ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
        double alpha = Double.NEGATIVE_INFINITY;
        double beta = Double.POSITIVE_INFINITY;
        Move bestMove = null;

        for (Move move : legalMoves) {
            board.applyMove(move);
            double score = alphaBeta(board, depth - 1, alpha, beta, maximizingColor, evaluator);
            board.undoMove();

            if (maximizing) {
                if (score > bestScore) {
                    bestScore = score;
                    bestMove = move;
                }
                alpha = Math.max(alpha, bestScore);
            } else {
                if (score < bestScore) {
                    bestScore = score;
                    bestMove = move;
                }
                beta = Math.min(beta, bestScore);
            }
        }

        return new SearchResult(bestMove, bestScore);
    }

    private double alphaBeta(
            Board board,
            int depth,
            double alpha,
            double beta,
            PieceColor maximizingColor,
            Evaluator evaluator) {
        if (board.isTerminal()) {
            return evaluateTerminalOrHeuristic(board, maximizingColor, evaluator, depth);
        }

        if (depth <= 0) {
            return evaluator.evaluate(board, maximizingColor);
        }

        List<Move> legalMoves = MoveOrdering.order(board, board.generateLegalMoves(board.getSideToMove()));
        if (legalMoves.isEmpty()) {
            return evaluateTerminalOrHeuristic(board, maximizingColor, evaluator, depth);
        }

        boolean maximizing = board.getSideToMove() == maximizingColor;

        if (maximizing) {
            double value = Double.NEGATIVE_INFINITY;
            for (Move move : legalMoves) {
                board.applyMove(move);
                value = Math.max(value, alphaBeta(board, depth - 1, alpha, beta, maximizingColor, evaluator));
                board.undoMove();

                alpha = Math.max(alpha, value);
                if (alpha >= beta) {
                    break;
                }
            }
            return value;
        }

        double value = Double.POSITIVE_INFINITY;
        for (Move move : legalMoves) {
            board.applyMove(move);
            value = Math.min(value, alphaBeta(board, depth - 1, alpha, beta, maximizingColor, evaluator));
            board.undoMove();

            beta = Math.min(beta, value);
            if (beta <= alpha) {
                break;
            }
        }
        return value;
    }

    private double evaluateTerminalOrHeuristic(
            Board board,
            PieceColor maximizingColor,
            Evaluator evaluator,
            int depthRemaining) {
        if (board.isCheckmate(maximizingColor)) {
            return -MATE_SCORE - depthRemaining;
        }
        if (board.isCheckmate(maximizingColor.opposite())) {
            return MATE_SCORE + depthRemaining;
        }
        if (board.isStalemate(PieceColor.WHITE) || board.isStalemate(PieceColor.BLACK)) {
            return 0.0;
        }
        return evaluator.evaluate(board, maximizingColor);
    }

    public record SearchResult(Move move, double score) {
    }
}
