package evaluation;

import model.Board;
import model.Piece;
import model.PieceColor;
import model.PieceType;

public class FeatureExtractor {
    private static final int[][] CENTER_SQUARES = {
            {3, 3}, {3, 4}, {4, 3}, {4, 4}
    };

    public FeatureVector extract(Board board, PieceColor perspective) {
        double material = materialDifference(board, perspective);
        double mobility = mobilityDifference(board, perspective);
        double kingSafety = kingSafetyDifference(board, perspective);
        double centerControl = centerControlDifference(board, perspective);
        return new FeatureVector(material, mobility, kingSafety, centerControl);
    }

    private double materialDifference(Board board, PieceColor perspective) {
        int own = 0;
        int opponent = 0;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                Piece piece = board.getPiece(row, col);
                if (piece == null) {
                    continue;
                }
                if (piece.color() == perspective) {
                    own += piece.value();
                } else {
                    opponent += piece.value();
                }
            }
        }
        return own - opponent;
    }

    private double mobilityDifference(Board board, PieceColor perspective) {
        int ownMoves = board.generateLegalMoves(perspective).size();
        int opponentMoves = board.generateLegalMoves(perspective.opposite()).size();
        return ownMoves - opponentMoves;
    }

    private double kingSafetyDifference(Board board, PieceColor perspective) {
        int own = kingShield(board, perspective);
        int opponent = kingShield(board, perspective.opposite());
        return own - opponent;
    }

    private double centerControlDifference(Board board, PieceColor perspective) {
        double score = 0.0;
        PieceColor opponent = perspective.opposite();
        for (int[] square : CENTER_SQUARES) {
            int row = square[0];
            int col = square[1];
            if (board.isSquareAttacked(row, col, perspective)) {
                score += 1.0;
            }
            if (board.isSquareAttacked(row, col, opponent)) {
                score -= 1.0;
            }
            Piece piece = board.getPiece(row, col);
            if (piece != null) {
                if (piece.color() == perspective) {
                    score += 0.5;
                } else {
                    score -= 0.5;
                }
            }
        }
        return score;
    }

    private int kingShield(Board board, PieceColor color) {
        int kingRow = -1;
        int kingCol = -1;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                Piece piece = board.getPiece(row, col);
                if (piece != null && piece.color() == color && piece.type() == PieceType.KING) {
                    kingRow = row;
                    kingCol = col;
                    break;
                }
            }
            if (kingRow != -1) {
                break;
            }
        }

        if (kingRow == -1) {
            return 0;
        }

        int safety = 0;
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) {
                    continue;
                }
                int row = kingRow + dr;
                int col = kingCol + dc;
                Piece piece = board.getPiece(row, col);
                if (piece != null && piece.color() == color) {
                    safety++;
                }
            }
        }

        if (board.isInCheck(color)) {
            safety -= 2;
        }
        return safety;
    }
}

