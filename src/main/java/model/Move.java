package model;

import java.util.Objects;

public final class Move {
    private final int fromRow;
    private final int fromCol;
    private final int toRow;
    private final int toCol;
    private final PieceType promotion;
    private final boolean enPassant;
    private final boolean castleKingSide;
    private final boolean castleQueenSide;

    public Move(int fromRow, int fromCol, int toRow, int toCol) {
        this(fromRow, fromCol, toRow, toCol, null, false, false, false);
    }

    public Move(int fromRow, int fromCol, int toRow, int toCol, PieceType promotion) {
        this(fromRow, fromCol, toRow, toCol, promotion, false, false, false);
    }

    private Move(
            int fromRow,
            int fromCol,
            int toRow,
            int toCol,
            PieceType promotion,
            boolean enPassant,
            boolean castleKingSide,
            boolean castleQueenSide) {
        this.fromRow = fromRow;
        this.fromCol = fromCol;
        this.toRow = toRow;
        this.toCol = toCol;
        this.promotion = promotion;
        this.enPassant = enPassant;
        this.castleKingSide = castleKingSide;
        this.castleQueenSide = castleQueenSide;
    }

    public static Move enPassant(int fromRow, int fromCol, int toRow, int toCol) {
        return new Move(fromRow, fromCol, toRow, toCol, null, true, false, false);
    }

    public static Move castleKingSide(PieceColor color) {
        int row = color == PieceColor.WHITE ? 7 : 0;
        return new Move(row, 4, row, 6, null, false, true, false);
    }

    public static Move castleQueenSide(PieceColor color) {
        int row = color == PieceColor.WHITE ? 7 : 0;
        return new Move(row, 4, row, 2, null, false, false, true);
    }

    public int fromRow() {
        return fromRow;
    }

    public int fromCol() {
        return fromCol;
    }

    public int toRow() {
        return toRow;
    }

    public int toCol() {
        return toCol;
    }

    public PieceType promotion() {
        return promotion;
    }

    public boolean isPromotion() {
        return promotion != null;
    }

    public boolean isEnPassant() {
        return enPassant;
    }

    public boolean isCastleKingSide() {
        return castleKingSide;
    }

    public boolean isCastleQueenSide() {
        return castleQueenSide;
    }

    public boolean isCastling() {
        return castleKingSide || castleQueenSide;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Move move)) {
            return false;
        }
        return fromRow == move.fromRow
                && fromCol == move.fromCol
                && toRow == move.toRow
                && toCol == move.toCol
                && enPassant == move.enPassant
                && castleKingSide == move.castleKingSide
                && castleQueenSide == move.castleQueenSide
                && promotion == move.promotion;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                fromRow,
                fromCol,
                toRow,
                toCol,
                promotion,
                enPassant,
                castleKingSide,
                castleQueenSide);
    }

    @Override
    public String toString() {
        return "Move{"
                + "from=(" + fromRow + "," + fromCol + ")"
                + ", to=(" + toRow + "," + toCol + ")"
                + (promotion != null ? ", promotion=" + promotion : "")
                + (enPassant ? ", enPassant=true" : "")
                + (castleKingSide ? ", O-O" : "")
                + (castleQueenSide ? ", O-O-O" : "")
                + "}";
    }
}

