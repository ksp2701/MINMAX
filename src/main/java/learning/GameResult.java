package learning;

import model.PieceColor;

public enum GameResult {
    WHITE_WIN,
    BLACK_WIN,
    DRAW;

    public int rewardFor(PieceColor perspective) {
        return switch (this) {
            case WHITE_WIN -> perspective == PieceColor.WHITE ? 1 : -1;
            case BLACK_WIN -> perspective == PieceColor.BLACK ? 1 : -1;
            case DRAW -> 0;
        };
    }
}

