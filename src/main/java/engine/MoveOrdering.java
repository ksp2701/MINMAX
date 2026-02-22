package engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import model.Board;
import model.Move;
import model.Piece;
import model.PieceType;

public final class MoveOrdering {
    private static final int CENTER_BONUS = 80;
    private static final int CASTLE_BONUS = 120;
    private static final int PROMOTION_BONUS = 350;
    private static final int CAPTURE_BONUS = 400;
    private static final int DEVELOPMENT_BONUS = 50;

    private MoveOrdering() {
    }

    public static List<Move> order(Board board, List<Move> legalMoves) {
        List<Move> ordered = new ArrayList<>(legalMoves);
        ordered.sort(Comparator.comparingInt((Move move) -> heuristicScore(board, move)).reversed());
        return ordered;
    }

    private static int heuristicScore(Board board, Move move) {
        int score = 0;
        Piece moving = board.getPiece(move.fromRow(), move.fromCol());
        if (moving == null) {
            return score;
        }

        Piece captured = move.isEnPassant()
                ? board.getPiece(move.fromRow(), move.toCol())
                : board.getPiece(move.toRow(), move.toCol());

        if (captured != null) {
            score += CAPTURE_BONUS + (captured.value() - (moving.value() / 10));
        }

        if (move.isPromotion()) {
            score += PROMOTION_BONUS + move.promotion().value();
        }

        if (move.isCastling()) {
            score += CASTLE_BONUS;
        }

        if (isCenterSquare(move.toRow(), move.toCol())) {
            score += CENTER_BONUS;
        }

        if (isDevelopmentMove(moving.type(), move.fromRow(), move.toRow())) {
            score += DEVELOPMENT_BONUS;
        }

        return score;
    }

    private static boolean isCenterSquare(int row, int col) {
        return (row == 3 || row == 4) && (col == 3 || col == 4);
    }

    private static boolean isDevelopmentMove(PieceType type, int fromRow, int toRow) {
        if (type != PieceType.KNIGHT && type != PieceType.BISHOP) {
            return false;
        }
        return Math.abs(fromRow - toRow) >= 1;
    }
}

