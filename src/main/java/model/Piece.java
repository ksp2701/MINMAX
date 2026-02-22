package model;

import java.util.Objects;

public final class Piece {
    private final PieceType type;
    private final PieceColor color;

    public Piece(PieceType type, PieceColor color) {
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.color = Objects.requireNonNull(color, "color must not be null");
    }

    public PieceType type() {
        return type;
    }

    public PieceColor color() {
        return color;
    }

    public int value() {
        return type.value();
    }

    @Override
    public String toString() {
        return color + "_" + type;
    }
}

