package autonomy;

import java.util.List;

import model.Board;
import model.Move;
import model.PieceType;

public final class UciMoveCodec {
    private UciMoveCodec() {
    }

    public static String toUci(Move move) {
        if (move == null) {
            throw new IllegalArgumentException("move must not be null");
        }
        StringBuilder builder = new StringBuilder();
        builder.append(squareName(move.fromRow(), move.fromCol()));
        builder.append(squareName(move.toRow(), move.toCol()));
        if (move.promotion() != null) {
            builder.append(toPromotionChar(move.promotion()));
        }
        return builder.toString();
    }

    public static Move parseUci(Board board, String uciMove) {
        if (board == null) {
            throw new IllegalArgumentException("board must not be null");
        }
        if (uciMove == null || uciMove.isBlank()) {
            throw new IllegalArgumentException("uciMove must not be null or blank");
        }

        String normalized = uciMove.trim().toLowerCase();
        if (normalized.length() < 4 || normalized.length() > 5) {
            throw new IllegalArgumentException("Invalid UCI move length: " + uciMove);
        }

        int fromCol = fileToCol(normalized.charAt(0));
        int fromRow = rankToRow(normalized.charAt(1));
        int toCol = fileToCol(normalized.charAt(2));
        int toRow = rankToRow(normalized.charAt(3));
        PieceType promotion = normalized.length() == 5 ? fromPromotionChar(normalized.charAt(4)) : null;

        List<Move> legalMoves = board.generateLegalMoves(board.getSideToMove());
        for (Move move : legalMoves) {
            if (move.fromRow() == fromRow
                    && move.fromCol() == fromCol
                    && move.toRow() == toRow
                    && move.toCol() == toCol
                    && move.promotion() == promotion) {
                return move;
            }
        }

        throw new IllegalArgumentException(
                "No matching legal move for UCI notation: "
                        + uciMove
                        + " (side to move: "
                        + board.getSideToMove()
                        + ")");
    }

    public static void applyMoves(Board board, String movesText) {
        if (movesText == null || movesText.isBlank()) {
            return;
        }
        String[] tokens = movesText.trim().split("\\s+");
        for (String token : tokens) {
            if (token.isBlank()) {
                continue;
            }
            Move move = parseUci(board, token);
            board.applyMove(move);
        }
    }

    public static int plyCount(String movesText) {
        if (movesText == null || movesText.isBlank()) {
            return 0;
        }
        int count = 0;
        for (String token : movesText.trim().split("\\s+")) {
            if (!token.isBlank()) {
                count++;
            }
        }
        return count;
    }

    private static String squareName(int row, int col) {
        return String.valueOf((char) ('a' + col)) + (8 - row);
    }

    private static int fileToCol(char file) {
        int col = file - 'a';
        if (col < 0 || col > 7) {
            throw new IllegalArgumentException("Invalid file in UCI move: " + file);
        }
        return col;
    }

    private static int rankToRow(char rank) {
        if (rank < '1' || rank > '8') {
            throw new IllegalArgumentException("Invalid rank in UCI move: " + rank);
        }
        return 8 - (rank - '0');
    }

    private static PieceType fromPromotionChar(char symbol) {
        return switch (symbol) {
            case 'q' -> PieceType.QUEEN;
            case 'r' -> PieceType.ROOK;
            case 'b' -> PieceType.BISHOP;
            case 'n' -> PieceType.KNIGHT;
            default -> throw new IllegalArgumentException("Invalid promotion piece: " + symbol);
        };
    }

    private static char toPromotionChar(PieceType pieceType) {
        return switch (pieceType) {
            case QUEEN -> 'q';
            case ROOK -> 'r';
            case BISHOP -> 'b';
            case KNIGHT -> 'n';
            case PAWN, KING -> throw new IllegalArgumentException("Invalid promotion type: " + pieceType);
        };
    }
}

