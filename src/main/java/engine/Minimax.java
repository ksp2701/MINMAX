package engine;

import java.util.List;

import evaluation.Evaluator;
import model.Board;
import model.Move;
import model.PieceColor;

public class Minimax {
    private static final double MATE_SCORE = 1_000_000.0;

    public SearchResult findBestMove(Board board, int depth, PieceColor maximizingColor, Evaluator evaluator) {
        List<Move> legalMoves = MoveOrdering.order(board, board.generateLegalMoves(board.getSideToMove()));
        if (legalMoves.isEmpty()) {
            return new SearchResult(null, evaluateTerminalOrHeuristic(board, maximizingColor, evaluator, depth));
        }

        boolean maximizing = board.getSideToMove() == maximizingColor;
        double bestScore = maximizing ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
        Move bestMove = null;

        for (Move move : legalMoves) {
            board.applyMove(move);
            double score = minimax(board, depth - 1, maximizingColor, evaluator);
            board.undoMove();

            if (maximizing && score > bestScore) {
                bestScore = score;
                bestMove = move;
            } else if (!maximizing && score < bestScore) {
                bestScore = score;
                bestMove = move;
            }
        }

        return new SearchResult(bestMove, bestScore);
    }

    private double minimax(Board board, int depth, PieceColor maximizingColor, Evaluator evaluator) {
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
        double best = maximizing ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;

        for (Move move : legalMoves) {
            board.applyMove(move);
            double score = minimax(board, depth - 1, maximizingColor, evaluator);
            board.undoMove();

            if (maximizing) {
                best = Math.max(best, score);
            } else {
                best = Math.min(best, score);
            }
        }

        return best;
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
