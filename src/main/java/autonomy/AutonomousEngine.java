package autonomy;

import engine.AlphaBeta;
import evaluation.EvaluationFeature;
import evaluation.Evaluator;
import model.Board;
import model.Move;
import opening.OpeningBook;
import strategy.PlayStyle;

import java.util.Map;

public class AutonomousEngine {
    private static final String START_POSITION_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private final AlphaBeta alphaBeta;
    private final Evaluator evaluator;
    private final int searchDepth;
    private final PlayStyle playStyle;
    private final boolean openingBookEnabled;
    private final OpeningBook openingBook;

    public AutonomousEngine(AlphaBeta alphaBeta, Evaluator evaluator, int searchDepth) {
        this(alphaBeta, evaluator, searchDepth, PlayStyle.BALANCED, true, OpeningBook.defaults());
    }

    public AutonomousEngine(
            AlphaBeta alphaBeta,
            Evaluator evaluator,
            int searchDepth,
            PlayStyle playStyle,
            boolean openingBookEnabled,
            OpeningBook openingBook) {
        if (alphaBeta == null) {
            throw new IllegalArgumentException("alphaBeta must not be null");
        }
        if (evaluator == null) {
            throw new IllegalArgumentException("evaluator must not be null");
        }
        if (searchDepth <= 0) {
            throw new IllegalArgumentException("searchDepth must be greater than 0");
        }
        this.alphaBeta = alphaBeta;
        this.evaluator = evaluator;
        this.searchDepth = searchDepth;
        this.playStyle = playStyle == null ? PlayStyle.BALANCED : playStyle;
        this.openingBookEnabled = openingBookEnabled;
        this.openingBook = openingBook == null ? OpeningBook.defaults() : openingBook;
    }

    public Move chooseMove(Board board) {
        return chooseMove(board, "", false);
    }

    public Move chooseMove(Board board, String movesUci) {
        return chooseMove(board, movesUci, true);
    }

    public Move chooseMove(Board board, String movesUci, boolean startPosition) {
        if (board == null) {
            throw new IllegalArgumentException("board must not be null");
        }

        if (openingBookEnabled && isBookSearchEligible(movesUci, startPosition)) {
            Move bookMove = openingBook.chooseBookMove(board, movesUci, playStyle);
            if (bookMove != null) {
                return bookMove;
            }
        }

        return findBestMoveWithStyle(board);
    }

    public String chooseMoveUci(String initialFen, String movesUci) {
        Board board = rebuildBoard(initialFen, movesUci);
        Move move = chooseMoveFromPosition(board, initialFen, movesUci);
        if (move == null) {
            return null;
        }
        return UciMoveCodec.toUci(move);
    }

    public Board rebuildBoard(String initialFen, String movesUci) {
        Board board = new Board();
        loadInitialPosition(board, initialFen);
        UciMoveCodec.applyMoves(board, movesUci);
        return board;
    }

    private void loadInitialPosition(Board board, String initialFen) {
        if (initialFen == null || initialFen.isBlank() || "startpos".equalsIgnoreCase(initialFen.trim())) {
            board.loadFromFen(START_POSITION_FEN);
            return;
        }
        board.loadFromFen(initialFen.trim());
    }

    private Move chooseMoveFromPosition(Board board, String initialFen, String movesUci) {
        boolean startPosition = initialFen == null
                || initialFen.isBlank()
                || "startpos".equalsIgnoreCase(initialFen.trim());
        return chooseMove(board, movesUci, startPosition);
    }

    private Move findBestMoveWithStyle(Board board) {
        Map<EvaluationFeature, Double> baseWeights = evaluator.getWeights();
        if (playStyle == PlayStyle.BALANCED) {
            AlphaBeta.SearchResult result = alphaBeta.findBestMove(board, searchDepth, board.getSideToMove(), evaluator);
            return result.move();
        }

        evaluator.setWeights(playStyle.applyTo(baseWeights));
        try {
            AlphaBeta.SearchResult result = alphaBeta.findBestMove(board, searchDepth, board.getSideToMove(), evaluator);
            return result.move();
        } finally {
            evaluator.setWeights(baseWeights);
        }
    }

    private boolean isBookSearchEligible(String movesUci, boolean startPosition) {
        return startPosition && UciMoveCodec.plyCount(movesUci) < openingBook.maxBookPly();
    }
}
