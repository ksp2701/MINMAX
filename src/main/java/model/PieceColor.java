package model;

public enum PieceColor {
    WHITE(-1),
    BLACK(1);

    private final int forwardDirection;

    PieceColor(int forwardDirection) {
        this.forwardDirection = forwardDirection;
    }

    public PieceColor opposite() {
        return this == WHITE ? BLACK : WHITE;
    }

    public int forwardDirection() {
        return forwardDirection;
    }
}

