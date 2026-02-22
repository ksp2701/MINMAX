package model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class Board {
    private static final int BOARD_SIZE = 8;
    private static final int[][] KNIGHT_DELTAS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
            {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };
    private static final int[][] KING_DELTAS = {
            {-1, -1}, {-1, 0}, {-1, 1},
            {0, -1},           {0, 1},
            {1, -1},  {1, 0},  {1, 1}
    };

    private final Piece[][] squares = new Piece[BOARD_SIZE][BOARD_SIZE];
    private final Deque<BoardState> history = new ArrayDeque<>();

    private PieceColor sideToMove = PieceColor.WHITE;

    private boolean whiteKingMoved;
    private boolean blackKingMoved;
    private boolean whiteQueenRookMoved;
    private boolean whiteKingRookMoved;
    private boolean blackQueenRookMoved;
    private boolean blackKingRookMoved;

    private int enPassantRow = -1;
    private int enPassantCol = -1;

    public Board() {
        reset();
    }

    public Board(Board other) {
        for (int row = 0; row < BOARD_SIZE; row++) {
            System.arraycopy(other.squares[row], 0, squares[row], 0, BOARD_SIZE);
        }
        sideToMove = other.sideToMove;
        whiteKingMoved = other.whiteKingMoved;
        blackKingMoved = other.blackKingMoved;
        whiteQueenRookMoved = other.whiteQueenRookMoved;
        whiteKingRookMoved = other.whiteKingRookMoved;
        blackQueenRookMoved = other.blackQueenRookMoved;
        blackKingRookMoved = other.blackKingRookMoved;
        enPassantRow = other.enPassantRow;
        enPassantCol = other.enPassantCol;
    }

    public void reset() {
        clearBoard();
        setupBackRank(PieceColor.BLACK, 0);
        setupPawns(PieceColor.BLACK, 1);
        setupPawns(PieceColor.WHITE, 6);
        setupBackRank(PieceColor.WHITE, 7);

        sideToMove = PieceColor.WHITE;
        whiteKingMoved = false;
        blackKingMoved = false;
        whiteQueenRookMoved = false;
        whiteKingRookMoved = false;
        blackQueenRookMoved = false;
        blackKingRookMoved = false;
        enPassantRow = -1;
        enPassantCol = -1;
        history.clear();
    }

    public void loadFromFen(String fen) {
        if (fen == null || fen.isBlank()) {
            throw new IllegalArgumentException("FEN must not be null or blank");
        }

        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 4) {
            throw new IllegalArgumentException("Invalid FEN, expected at least 4 fields: " + fen);
        }

        clearBoard();
        parsePiecePlacement(parts[0]);
        sideToMove = parseActiveColor(parts[1]);
        parseCastlingRights(parts[2]);
        parseEnPassant(parts[3]);
        history.clear();
    }

    public Board copy() {
        return new Board(this);
    }

    public Piece getPiece(int row, int col) {
        if (!inBounds(row, col)) {
            return null;
        }
        return squares[row][col];
    }

    public void setPiece(int row, int col, Piece piece) {
        if (inBounds(row, col)) {
            squares[row][col] = piece;
        }
    }

    public PieceColor getSideToMove() {
        return sideToMove;
    }

    public List<Move> generateLegalMoves() {
        return generateLegalMoves(sideToMove);
    }

    public List<Move> generateLegalMoves(PieceColor color) {
        List<Move> legalMoves = new ArrayList<>();
        for (Move move : generatePseudoLegalMoves(color)) {
            applyMove(move);
            boolean stillInCheck = isInCheck(color);
            undoMove();
            if (!stillInCheck) {
                legalMoves.add(move);
            }
        }
        return legalMoves;
    }

    public boolean isInCheck(PieceColor color) {
        int[] kingPosition = findKing(color);
        if (kingPosition == null) {
            return false;
        }
        return isSquareAttacked(kingPosition[0], kingPosition[1], color.opposite());
    }

    public boolean isCheckmate(PieceColor color) {
        return isInCheck(color) && generateLegalMoves(color).isEmpty();
    }

    public boolean isStalemate(PieceColor color) {
        return !isInCheck(color) && generateLegalMoves(color).isEmpty();
    }

    public boolean isTerminal() {
        return isCheckmate(PieceColor.WHITE)
                || isCheckmate(PieceColor.BLACK)
                || isStalemate(sideToMove);
    }

    public PieceColor winner() {
        if (isCheckmate(PieceColor.WHITE)) {
            return PieceColor.BLACK;
        }
        if (isCheckmate(PieceColor.BLACK)) {
            return PieceColor.WHITE;
        }
        return null;
    }

    public void applyMove(Move move) {
        Piece movedPiece = getPiece(move.fromRow(), move.fromCol());
        if (movedPiece == null) {
            throw new IllegalStateException("No piece at source square: " + move);
        }
        Piece capturedPiece = move.isEnPassant()
                ? getPiece(move.fromRow(), move.toCol())
                : getPiece(move.toRow(), move.toCol());

        history.push(new BoardState(
                move,
                movedPiece,
                capturedPiece,
                sideToMove,
                whiteKingMoved,
                blackKingMoved,
                whiteQueenRookMoved,
                whiteKingRookMoved,
                blackQueenRookMoved,
                blackKingRookMoved,
                enPassantRow,
                enPassantCol));

        enPassantRow = -1;
        enPassantCol = -1;

        if (move.isCastling()) {
            applyCastlingMove(move, movedPiece);
        } else {
            squares[move.fromRow()][move.fromCol()] = null;

            if (move.isEnPassant()) {
                squares[move.fromRow()][move.toCol()] = null;
            }

            Piece placedPiece = movedPiece;
            if (movedPiece.type() == PieceType.PAWN && (move.toRow() == 0 || move.toRow() == 7)) {
                PieceType promotion = move.promotion() == null ? PieceType.QUEEN : move.promotion();
                placedPiece = new Piece(promotion, movedPiece.color());
            }
            squares[move.toRow()][move.toCol()] = placedPiece;
        }

        updateCastlingRightsAfterMove(move, movedPiece, capturedPiece);
        updateEnPassantTarget(move, movedPiece);
        sideToMove = sideToMove.opposite();
    }

    public void undoMove() {
        BoardState state = history.pollFirst();
        if (state == null) {
            return;
        }

        Move move = state.move();
        Piece movedPiece = state.movedPiece();

        if (move.isCastling()) {
            undoCastlingMove(move, movedPiece);
        } else {
            squares[move.fromRow()][move.fromCol()] = movedPiece;

            if (move.isEnPassant()) {
                squares[move.toRow()][move.toCol()] = null;
                squares[move.fromRow()][move.toCol()] = state.capturedPiece();
            } else {
                squares[move.toRow()][move.toCol()] = state.capturedPiece();
            }
        }

        sideToMove = state.previousSideToMove();
        whiteKingMoved = state.whiteKingMoved();
        blackKingMoved = state.blackKingMoved();
        whiteQueenRookMoved = state.whiteQueenRookMoved();
        whiteKingRookMoved = state.whiteKingRookMoved();
        blackQueenRookMoved = state.blackQueenRookMoved();
        blackKingRookMoved = state.blackKingRookMoved();
        enPassantRow = state.previousEnPassantRow();
        enPassantCol = state.previousEnPassantCol();
    }

    public boolean isSquareAttacked(int row, int col, PieceColor byColor) {
        int pawnRow = row + (byColor == PieceColor.WHITE ? 1 : -1);
        for (int dc : new int[]{-1, 1}) {
            int pawnCol = col + dc;
            if (inBounds(pawnRow, pawnCol)) {
                Piece piece = squares[pawnRow][pawnCol];
                if (isPiece(piece, byColor, PieceType.PAWN)) {
                    return true;
                }
            }
        }

        for (int[] delta : KNIGHT_DELTAS) {
            int checkRow = row + delta[0];
            int checkCol = col + delta[1];
            if (inBounds(checkRow, checkCol)) {
                Piece piece = squares[checkRow][checkCol];
                if (isPiece(piece, byColor, PieceType.KNIGHT)) {
                    return true;
                }
            }
        }

        for (int[] delta : KING_DELTAS) {
            int checkRow = row + delta[0];
            int checkCol = col + delta[1];
            if (inBounds(checkRow, checkCol)) {
                Piece piece = squares[checkRow][checkCol];
                if (isPiece(piece, byColor, PieceType.KING)) {
                    return true;
                }
            }
        }

        if (isAttackedBySlidingPiece(row, col, byColor, new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}, PieceType.ROOK, PieceType.QUEEN)) {
            return true;
        }

        return isAttackedBySlidingPiece(
                row,
                col,
                byColor,
                new int[][]{{-1, -1}, {-1, 1}, {1, -1}, {1, 1}},
                PieceType.BISHOP,
                PieceType.QUEEN);
    }

    private List<Move> generatePseudoLegalMoves(PieceColor color) {
        List<Move> moves = new ArrayList<>();
        for (int row = 0; row < BOARD_SIZE; row++) {
            for (int col = 0; col < BOARD_SIZE; col++) {
                Piece piece = squares[row][col];
                if (piece == null || piece.color() != color) {
                    continue;
                }
                switch (piece.type()) {
                    case PAWN -> addPawnMoves(row, col, piece.color(), moves);
                    case KNIGHT -> addKnightMoves(row, col, piece.color(), moves);
                    case BISHOP -> addSlidingMoves(row, col, piece.color(), moves, new int[][]{{-1, -1}, {-1, 1}, {1, -1}, {1, 1}});
                    case ROOK -> addSlidingMoves(row, col, piece.color(), moves, new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}});
                    case QUEEN -> addSlidingMoves(
                            row,
                            col,
                            piece.color(),
                            moves,
                            new int[][]{{-1, -1}, {-1, 1}, {1, -1}, {1, 1}, {-1, 0}, {1, 0}, {0, -1}, {0, 1}});
                    case KING -> addKingMoves(row, col, piece.color(), moves);
                }
            }
        }
        return moves;
    }

    private void addPawnMoves(int row, int col, PieceColor color, List<Move> moves) {
        int direction = color.forwardDirection();
        int oneStepRow = row + direction;
        if (inBounds(oneStepRow, col) && squares[oneStepRow][col] == null) {
            addPawnMoveWithPromotion(row, col, oneStepRow, col, color, moves);
            int startRow = color == PieceColor.WHITE ? 6 : 1;
            int twoStepRow = row + (2 * direction);
            if (row == startRow && inBounds(twoStepRow, col) && squares[twoStepRow][col] == null) {
                moves.add(new Move(row, col, twoStepRow, col));
            }
        }

        for (int dc : new int[]{-1, 1}) {
            int targetRow = row + direction;
            int targetCol = col + dc;
            if (!inBounds(targetRow, targetCol)) {
                continue;
            }
            Piece target = squares[targetRow][targetCol];
            if (target != null && target.color() != color && target.type() != PieceType.KING) {
                addPawnMoveWithPromotion(row, col, targetRow, targetCol, color, moves);
            }
            if (targetRow == enPassantRow && targetCol == enPassantCol) {
                moves.add(Move.enPassant(row, col, targetRow, targetCol));
            }
        }
    }

    private void addPawnMoveWithPromotion(
            int fromRow,
            int fromCol,
            int toRow,
            int toCol,
            PieceColor color,
            List<Move> moves) {
        int promotionRow = color == PieceColor.WHITE ? 0 : 7;
        if (toRow == promotionRow) {
            moves.add(new Move(fromRow, fromCol, toRow, toCol, PieceType.QUEEN));
            moves.add(new Move(fromRow, fromCol, toRow, toCol, PieceType.ROOK));
            moves.add(new Move(fromRow, fromCol, toRow, toCol, PieceType.BISHOP));
            moves.add(new Move(fromRow, fromCol, toRow, toCol, PieceType.KNIGHT));
        } else {
            moves.add(new Move(fromRow, fromCol, toRow, toCol));
        }
    }

    private void addKnightMoves(int row, int col, PieceColor color, List<Move> moves) {
        for (int[] delta : KNIGHT_DELTAS) {
            int targetRow = row + delta[0];
            int targetCol = col + delta[1];
            if (!inBounds(targetRow, targetCol)) {
                continue;
            }
            Piece target = squares[targetRow][targetCol];
            if (target == null || (target.color() != color && target.type() != PieceType.KING)) {
                moves.add(new Move(row, col, targetRow, targetCol));
            }
        }
    }

    private void addSlidingMoves(int row, int col, PieceColor color, List<Move> moves, int[][] directions) {
        for (int[] direction : directions) {
            int currentRow = row + direction[0];
            int currentCol = col + direction[1];
            while (inBounds(currentRow, currentCol)) {
                Piece target = squares[currentRow][currentCol];
                if (target == null) {
                    moves.add(new Move(row, col, currentRow, currentCol));
                } else {
                    if (target.color() != color && target.type() != PieceType.KING) {
                        moves.add(new Move(row, col, currentRow, currentCol));
                    }
                    break;
                }
                currentRow += direction[0];
                currentCol += direction[1];
            }
        }
    }

    private void addKingMoves(int row, int col, PieceColor color, List<Move> moves) {
        for (int[] delta : KING_DELTAS) {
            int targetRow = row + delta[0];
            int targetCol = col + delta[1];
            if (!inBounds(targetRow, targetCol)) {
                continue;
            }
            Piece target = squares[targetRow][targetCol];
            if (target == null || (target.color() != color && target.type() != PieceType.KING)) {
                moves.add(new Move(row, col, targetRow, targetCol));
            }
        }

        addCastlingMoves(color, moves);
    }

    private void addCastlingMoves(PieceColor color, List<Move> moves) {
        int row = color == PieceColor.WHITE ? 7 : 0;
        int kingCol = 4;
        Piece king = squares[row][kingCol];
        if (!isPiece(king, color, PieceType.KING) || isInCheck(color)) {
            return;
        }

        if (canCastleKingSide(color)) {
            moves.add(Move.castleKingSide(color));
        }
        if (canCastleQueenSide(color)) {
            moves.add(Move.castleQueenSide(color));
        }
    }

    private boolean canCastleKingSide(PieceColor color) {
        int row = color == PieceColor.WHITE ? 7 : 0;
        if (color == PieceColor.WHITE) {
            if (whiteKingMoved || whiteKingRookMoved) {
                return false;
            }
        } else if (blackKingMoved || blackKingRookMoved) {
            return false;
        }

        if (!isPiece(squares[row][7], color, PieceType.ROOK)) {
            return false;
        }

        if (squares[row][5] != null || squares[row][6] != null) {
            return false;
        }

        return !isSquareAttacked(row, 5, color.opposite()) && !isSquareAttacked(row, 6, color.opposite());
    }

    private boolean canCastleQueenSide(PieceColor color) {
        int row = color == PieceColor.WHITE ? 7 : 0;
        if (color == PieceColor.WHITE) {
            if (whiteKingMoved || whiteQueenRookMoved) {
                return false;
            }
        } else if (blackKingMoved || blackQueenRookMoved) {
            return false;
        }

        if (!isPiece(squares[row][0], color, PieceType.ROOK)) {
            return false;
        }

        if (squares[row][1] != null || squares[row][2] != null || squares[row][3] != null) {
            return false;
        }

        return !isSquareAttacked(row, 3, color.opposite()) && !isSquareAttacked(row, 2, color.opposite());
    }

    private boolean isAttackedBySlidingPiece(
            int row,
            int col,
            PieceColor byColor,
            int[][] directions,
            PieceType pieceTypeA,
            PieceType pieceTypeB) {
        for (int[] direction : directions) {
            int checkRow = row + direction[0];
            int checkCol = col + direction[1];
            while (inBounds(checkRow, checkCol)) {
                Piece piece = squares[checkRow][checkCol];
                if (piece != null) {
                    if (piece.color() == byColor && (piece.type() == pieceTypeA || piece.type() == pieceTypeB)) {
                        return true;
                    }
                    break;
                }
                checkRow += direction[0];
                checkCol += direction[1];
            }
        }
        return false;
    }

    private int[] findKing(PieceColor color) {
        for (int row = 0; row < BOARD_SIZE; row++) {
            for (int col = 0; col < BOARD_SIZE; col++) {
                if (isPiece(squares[row][col], color, PieceType.KING)) {
                    return new int[]{row, col};
                }
            }
        }
        return null;
    }

    private void applyCastlingMove(Move move, Piece movedPiece) {
        int row = movedPiece.color() == PieceColor.WHITE ? 7 : 0;
        squares[row][4] = null;
        squares[row][move.toCol()] = movedPiece;
        if (move.isCastleKingSide()) {
            Piece rook = squares[row][7];
            squares[row][5] = rook;
            squares[row][7] = null;
        } else {
            Piece rook = squares[row][0];
            squares[row][3] = rook;
            squares[row][0] = null;
        }
    }

    private void undoCastlingMove(Move move, Piece movedPiece) {
        int row = movedPiece.color() == PieceColor.WHITE ? 7 : 0;
        squares[row][4] = movedPiece;
        squares[row][move.toCol()] = null;
        if (move.isCastleKingSide()) {
            Piece rook = squares[row][5];
            squares[row][7] = rook;
            squares[row][5] = null;
        } else {
            Piece rook = squares[row][3];
            squares[row][0] = rook;
            squares[row][3] = null;
        }
    }

    private void updateCastlingRightsAfterMove(Move move, Piece movedPiece, Piece capturedPiece) {
        if (movedPiece.type() == PieceType.KING) {
            if (movedPiece.color() == PieceColor.WHITE) {
                whiteKingMoved = true;
            } else {
                blackKingMoved = true;
            }
        }

        if (movedPiece.type() == PieceType.ROOK) {
            markRookAsMoved(movedPiece.color(), move.fromRow(), move.fromCol());
        }

        if (capturedPiece != null && capturedPiece.type() == PieceType.ROOK) {
            markRookAsMoved(capturedPiece.color(), move.toRow(), move.toCol());
            if (move.isEnPassant()) {
                markRookAsMoved(capturedPiece.color(), move.fromRow(), move.toCol());
            }
        }
    }

    private void markRookAsMoved(PieceColor color, int row, int col) {
        if (color == PieceColor.WHITE && row == 7 && col == 0) {
            whiteQueenRookMoved = true;
        } else if (color == PieceColor.WHITE && row == 7 && col == 7) {
            whiteKingRookMoved = true;
        } else if (color == PieceColor.BLACK && row == 0 && col == 0) {
            blackQueenRookMoved = true;
        } else if (color == PieceColor.BLACK && row == 0 && col == 7) {
            blackKingRookMoved = true;
        }
    }

    private void updateEnPassantTarget(Move move, Piece movedPiece) {
        if (movedPiece.type() == PieceType.PAWN && Math.abs(move.toRow() - move.fromRow()) == 2) {
            enPassantRow = (move.toRow() + move.fromRow()) / 2;
            enPassantCol = move.fromCol();
        }
    }

    private void clearBoard() {
        for (int row = 0; row < BOARD_SIZE; row++) {
            for (int col = 0; col < BOARD_SIZE; col++) {
                squares[row][col] = null;
            }
        }
    }

    private void parsePiecePlacement(String placement) {
        String[] ranks = placement.split("/");
        if (ranks.length != BOARD_SIZE) {
            throw new IllegalArgumentException("Invalid FEN board field: " + placement);
        }

        for (int row = 0; row < BOARD_SIZE; row++) {
            int col = 0;
            for (char symbol : ranks[row].toCharArray()) {
                if (Character.isDigit(symbol)) {
                    col += symbol - '0';
                    continue;
                }

                if (col >= BOARD_SIZE) {
                    throw new IllegalArgumentException("Invalid FEN rank width: " + ranks[row]);
                }

                squares[row][col] = parsePiece(symbol);
                col++;
            }

            if (col != BOARD_SIZE) {
                throw new IllegalArgumentException("Invalid FEN rank width: " + ranks[row]);
            }
        }
    }

    private Piece parsePiece(char symbol) {
        PieceColor color = Character.isUpperCase(symbol) ? PieceColor.WHITE : PieceColor.BLACK;
        char normalized = Character.toLowerCase(symbol);
        PieceType type = switch (normalized) {
            case 'p' -> PieceType.PAWN;
            case 'n' -> PieceType.KNIGHT;
            case 'b' -> PieceType.BISHOP;
            case 'r' -> PieceType.ROOK;
            case 'q' -> PieceType.QUEEN;
            case 'k' -> PieceType.KING;
            default -> throw new IllegalArgumentException("Invalid FEN piece symbol: " + symbol);
        };
        return new Piece(type, color);
    }

    private PieceColor parseActiveColor(String activeColorField) {
        return switch (activeColorField) {
            case "w" -> PieceColor.WHITE;
            case "b" -> PieceColor.BLACK;
            default -> throw new IllegalArgumentException("Invalid FEN active color: " + activeColorField);
        };
    }

    private void parseCastlingRights(String castlingField) {
        if ("-".equals(castlingField)) {
            whiteKingMoved = true;
            blackKingMoved = true;
            whiteQueenRookMoved = true;
            whiteKingRookMoved = true;
            blackQueenRookMoved = true;
            blackKingRookMoved = true;
            return;
        }

        boolean whiteKingSide = castlingField.contains("K");
        boolean whiteQueenSide = castlingField.contains("Q");
        boolean blackKingSide = castlingField.contains("k");
        boolean blackQueenSide = castlingField.contains("q");

        whiteKingMoved = !(whiteKingSide || whiteQueenSide);
        blackKingMoved = !(blackKingSide || blackQueenSide);
        whiteKingRookMoved = !whiteKingSide;
        whiteQueenRookMoved = !whiteQueenSide;
        blackKingRookMoved = !blackKingSide;
        blackQueenRookMoved = !blackQueenSide;
    }

    private void parseEnPassant(String enPassantField) {
        if ("-".equals(enPassantField)) {
            enPassantRow = -1;
            enPassantCol = -1;
            return;
        }

        if (enPassantField.length() != 2) {
            throw new IllegalArgumentException("Invalid FEN en passant square: " + enPassantField);
        }

        char file = enPassantField.charAt(0);
        char rank = enPassantField.charAt(1);
        int col = file - 'a';
        int row = 8 - (rank - '0');
        if (!inBounds(row, col)) {
            throw new IllegalArgumentException("Invalid FEN en passant square: " + enPassantField);
        }

        enPassantRow = row;
        enPassantCol = col;
    }

    private void setupBackRank(PieceColor color, int row) {
        squares[row][0] = new Piece(PieceType.ROOK, color);
        squares[row][1] = new Piece(PieceType.KNIGHT, color);
        squares[row][2] = new Piece(PieceType.BISHOP, color);
        squares[row][3] = new Piece(PieceType.QUEEN, color);
        squares[row][4] = new Piece(PieceType.KING, color);
        squares[row][5] = new Piece(PieceType.BISHOP, color);
        squares[row][6] = new Piece(PieceType.KNIGHT, color);
        squares[row][7] = new Piece(PieceType.ROOK, color);
    }

    private void setupPawns(PieceColor color, int row) {
        for (int col = 0; col < BOARD_SIZE; col++) {
            squares[row][col] = new Piece(PieceType.PAWN, color);
        }
    }

    private boolean isPiece(Piece piece, PieceColor color, PieceType type) {
        return piece != null && piece.color() == color && piece.type() == type;
    }

    private boolean inBounds(int row, int col) {
        return row >= 0 && row < BOARD_SIZE && col >= 0 && col < BOARD_SIZE;
    }

    private record BoardState(
            Move move,
            Piece movedPiece,
            Piece capturedPiece,
            PieceColor previousSideToMove,
            boolean whiteKingMoved,
            boolean blackKingMoved,
            boolean whiteQueenRookMoved,
            boolean whiteKingRookMoved,
            boolean blackQueenRookMoved,
            boolean blackKingRookMoved,
            int previousEnPassantRow,
            int previousEnPassantCol) {
    }
}
