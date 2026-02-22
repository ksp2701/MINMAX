package learning;

import model.Board;
import model.PieceColor;

public final class GameResultResolver {
    private GameResultResolver() {
    }

    public static GameResult resolve(Board board, int plyCount, int maxPlies) {
        if (board.isCheckmate(PieceColor.WHITE)) {
            return GameResult.BLACK_WIN;
        }
        if (board.isCheckmate(PieceColor.BLACK)) {
            return GameResult.WHITE_WIN;
        }
        if (board.isStalemate(PieceColor.WHITE) || board.isStalemate(PieceColor.BLACK) || plyCount >= maxPlies) {
            return GameResult.DRAW;
        }
        return GameResult.DRAW;
    }
}

