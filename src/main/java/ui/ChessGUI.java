package ui;

import engine.AlphaBeta;
import evaluation.Evaluator;
import learning.GameResult;
import learning.GameResultResolver;
import learning.LearningManager;
import model.Board;
import model.Move;
import model.Piece;
import model.PieceColor;
import model.PieceType;
import storage.WeightConfig;
import storage.WeightStore;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

public class ChessGUI {
    private static final int MIN_SPEED = 1;
    private static final int MAX_SPEED = 20;

    private static final Color BOARD_LIGHT = new Color(240, 217, 181);
    private static final Color BOARD_DARK = new Color(181, 136, 99);
    private static final Color HIGHLIGHT_FROM = new Color(66, 133, 244, 130);
    private static final Color HIGHLIGHT_TO = new Color(52, 168, 83, 130);
    private static final Color PIECE_WHITE = new Color(246, 246, 246);
    private static final Color PIECE_BLACK = new Color(20, 20, 20);
    private static final Color STATUS_BG = new Color(247, 248, 252);

    private final int searchDepth;
    private final int maxPlies;

    private final WeightStore weightStore;
    private final Evaluator evaluator;
    private final LearningManager learningManager;
    private final AlphaBeta alphaBeta;
    private final Board board;

    private JFrame frame;
    private BoardPanel boardPanel;
    private JButton autoPlayButton;
    private JButton stepButton;
    private JButton resetButton;
    private JButton slowerButton;
    private JButton fasterButton;
    private JLabel statusLabel;
    private JLabel speedLabel;
    private JSlider speedSlider;
    private DefaultListModel<String> moveHistoryModel;
    private Timer playbackTimer;
    private SwingWorker<AlphaBeta.SearchResult, Void> currentWorker;

    private Move lastMove;
    private int plyCount;
    private boolean autoPlay;
    private boolean gameFinished;
    private long sessionId;

    public ChessGUI() {
        this(3, 120);
    }

    public ChessGUI(int searchDepth, int maxPlies) {
        this.searchDepth = searchDepth;
        this.maxPlies = maxPlies;
        this.weightStore = new WeightStore();
        WeightConfig config = weightStore.loadOrDefault();
        this.evaluator = new Evaluator(config.weights());
        this.learningManager = new LearningManager(evaluator, weightStore, config);
        this.alphaBeta = new AlphaBeta();
        this.board = new Board();
    }

    public void launch() {
        SwingUtilities.invokeLater(this::createAndShowUi);
    }

    private void createAndShowUi() {
        frame = new JFrame("MINMAX Chess Playback");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setLayout(new BorderLayout(12, 12));

        boardPanel = new BoardPanel();
        boardPanel.setPreferredSize(new Dimension(640, 640));
        frame.add(boardPanel, BorderLayout.CENTER);

        frame.add(createControlsPanel(), BorderLayout.SOUTH);
        frame.add(createSidebarPanel(), BorderLayout.EAST);

        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdownBackgroundWork();
            }
        });

        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);

        resetGameState("Ready. Press Auto Play to start.");
    }

    private JPanel createControlsPanel() {
        JPanel controls = new JPanel(new BorderLayout(8, 8));
        controls.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel leftControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        autoPlayButton = new JButton("Auto Play");
        autoPlayButton.addActionListener(e -> toggleAutoPlay());
        stepButton = new JButton("Step");
        stepButton.addActionListener(e -> requestNextMove());
        resetButton = new JButton("Reset");
        resetButton.addActionListener(e -> resetGameState("Board reset."));
        slowerButton = new JButton("-");
        slowerButton.addActionListener(e -> adjustSpeed(-1));
        fasterButton = new JButton("+");
        fasterButton.addActionListener(e -> adjustSpeed(1));

        speedSlider = new JSlider(MIN_SPEED, MAX_SPEED, 10);
        speedSlider.setPreferredSize(new Dimension(170, 36));
        speedSlider.addChangeListener(e -> updatePlaybackDelay());
        speedLabel = new JLabel();
        updateSpeedLabel();

        leftControls.add(autoPlayButton);
        leftControls.add(stepButton);
        leftControls.add(resetButton);
        leftControls.add(Box.createHorizontalStrut(10));
        leftControls.add(new JLabel("Speed"));
        leftControls.add(slowerButton);
        leftControls.add(speedSlider);
        leftControls.add(fasterButton);
        leftControls.add(speedLabel);

        statusLabel = new JLabel();
        statusLabel.setOpaque(true);
        statusLabel.setBackground(STATUS_BG);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

        controls.add(leftControls, BorderLayout.WEST);
        controls.add(statusLabel, BorderLayout.CENTER);

        playbackTimer = new Timer(delayFromSpeed(speedSlider.getValue()), e -> requestNextMove());
        playbackTimer.setRepeats(true);

        return controls;
    }

    private JPanel createSidebarPanel() {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 10));
        side.setPreferredSize(new Dimension(260, 640));

        JLabel title = new JLabel("Moves", SwingConstants.LEFT);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        title.setAlignmentX(JLabel.LEFT_ALIGNMENT);

        moveHistoryModel = new DefaultListModel<>();
        JList<String> movesList = new JList<>(moveHistoryModel);
        JScrollPane scrollPane = new JScrollPane(movesList);
        scrollPane.setAlignmentX(JScrollPane.LEFT_ALIGNMENT);

        side.add(title);
        side.add(Box.createVerticalStrut(8));
        side.add(scrollPane);
        return side;
    }

    private void toggleAutoPlay() {
        if (gameFinished) {
            return;
        }
        autoPlay = !autoPlay;
        if (autoPlay) {
            playbackTimer.start();
            requestNextMove();
        } else {
            playbackTimer.stop();
        }
        updateControlState();
    }

    private void requestNextMove() {
        if (gameFinished || currentWorker != null) {
            return;
        }
        if (isGameOverPosition()) {
            finishGame();
            return;
        }

        Board searchBoard = board.copy();
        PieceColor side = searchBoard.getSideToMove();
        long workerSession = sessionId;

        statusLabel.setText("Thinking: " + side + " to move...");
        updateControlState();

        SwingWorker<AlphaBeta.SearchResult, Void> worker = new SwingWorker<>() {
            @Override
            protected AlphaBeta.SearchResult doInBackground() {
                return alphaBeta.findBestMove(searchBoard, searchDepth, side, evaluator);
            }

            @Override
            protected void done() {
                try {
                    if (isCancelled() || workerSession != sessionId) {
                        return;
                    }
                    AlphaBeta.SearchResult result = get();
                    applySearchResult(side, result);
                } catch (Exception ex) {
                    autoPlay = false;
                    playbackTimer.stop();
                    statusLabel.setText("Error during search: " + ex.getMessage());
                } finally {
                    if (currentWorker == this) {
                        currentWorker = null;
                        updateControlState();
                    }
                }
            }
        };

        currentWorker = worker;
        worker.execute();
    }

    private void applySearchResult(PieceColor side, AlphaBeta.SearchResult result) {
        if (result == null || result.move() == null) {
            finishGame();
            return;
        }

        Move move = result.move();
        String notation = moveToText(move);
        board.applyMove(move);
        lastMove = move;
        plyCount++;

        moveHistoryModel.addElement(formatHistoryEntry(side, plyCount, notation, result.score()));
        boardPanel.repaint();

        if (isGameOverPosition()) {
            finishGame();
            return;
        }

        statusLabel.setText(
                "Ply " + plyCount
                        + " complete. Next: "
                        + board.getSideToMove()
                        + " | Eval: "
                        + String.format("%.2f", result.score()));
    }

    private void finishGame() {
        if (gameFinished) {
            return;
        }
        gameFinished = true;
        autoPlay = false;
        playbackTimer.stop();
        cancelWorker();

        GameResult result = GameResultResolver.resolve(board, plyCount, maxPlies);
        learningManager.onGameFinished(result, board, PieceColor.WHITE);
        statusLabel.setText(
                "Game finished: "
                        + result
                        + " in "
                        + plyCount
                        + " plies. Intelligence="
                        + learningManager.getIntelligenceCount());
        updateControlState();
    }

    private boolean isGameOverPosition() {
        return board.isCheckmate(PieceColor.WHITE)
                || board.isCheckmate(PieceColor.BLACK)
                || board.isStalemate(board.getSideToMove())
                || plyCount >= maxPlies;
    }

    private void resetGameState(String statusText) {
        sessionId++;
        gameFinished = false;
        autoPlay = false;
        plyCount = 0;
        lastMove = null;
        playbackTimer.stop();
        cancelWorker();

        board.reset();
        moveHistoryModel.clear();
        boardPanel.repaint();

        statusLabel.setText(statusText);
        updateControlState();
    }

    private void cancelWorker() {
        if (currentWorker != null) {
            currentWorker.cancel(true);
            currentWorker = null;
        }
    }

    private void shutdownBackgroundWork() {
        playbackTimer.stop();
        cancelWorker();
    }

    private void adjustSpeed(int delta) {
        int target = Math.max(MIN_SPEED, Math.min(MAX_SPEED, speedSlider.getValue() + delta));
        speedSlider.setValue(target);
    }

    private void updatePlaybackDelay() {
        int delay = delayFromSpeed(speedSlider.getValue());
        playbackTimer.setDelay(delay);
        playbackTimer.setInitialDelay(delay);
        updateSpeedLabel();
    }

    private void updateSpeedLabel() {
        speedLabel.setText(delayFromSpeed(speedSlider.getValue()) + " ms/move");
    }

    private int delayFromSpeed(int speed) {
        return 2100 - (speed * 100);
    }

    private void updateControlState() {
        boolean busy = currentWorker != null;
        autoPlayButton.setText(autoPlay ? "Pause" : "Auto Play");
        autoPlayButton.setEnabled(!busy && !gameFinished);
        stepButton.setEnabled(!busy && !autoPlay && !gameFinished);
        resetButton.setEnabled(!busy);
        slowerButton.setEnabled(!busy);
        fasterButton.setEnabled(!busy);
        speedSlider.setEnabled(!busy);
    }

    private String formatHistoryEntry(PieceColor side, int ply, String notation, double score) {
        int fullMove = (ply + 1) / 2;
        return fullMove + ". " + side + " " + notation + " (eval " + String.format("%.2f", score) + ")";
    }

    private String moveToText(Move move) {
        if (move.isCastleKingSide()) {
            return "O-O";
        }
        if (move.isCastleQueenSide()) {
            return "O-O-O";
        }

        StringBuilder text = new StringBuilder();
        text.append(squareName(move.fromRow(), move.fromCol()))
                .append("-")
                .append(squareName(move.toRow(), move.toCol()));
        if (move.promotion() != null) {
            text.append("=").append(pieceLetter(move.promotion()));
        }
        if (move.isEnPassant()) {
            text.append(" e.p.");
        }
        return text.toString();
    }

    private String squareName(int row, int col) {
        char file = (char) ('a' + col);
        int rank = 8 - row;
        return file + String.valueOf(rank);
    }

    private String pieceLetter(PieceType type) {
        return switch (type) {
            case PAWN -> "P";
            case KNIGHT -> "N";
            case BISHOP -> "B";
            case ROOK -> "R";
            case QUEEN -> "Q";
            case KING -> "K";
        };
    }

    private String pieceSymbol(Piece piece) {
        String symbol = pieceLetter(piece.type());
        return piece.color() == PieceColor.WHITE ? symbol : symbol.toLowerCase();
    }

    private final class BoardPanel extends JPanel {
        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int boardPixels = Math.min(getWidth(), getHeight());
            int square = boardPixels / 8;
            int xOffset = (getWidth() - (square * 8)) / 2;
            int yOffset = (getHeight() - (square * 8)) / 2;

            Font pieceFont = getFont().deriveFont(Font.BOLD, Math.max(20f, square * 0.62f));
            g.setFont(pieceFont);
            FontMetrics metrics = g.getFontMetrics();

            for (int row = 0; row < 8; row++) {
                for (int col = 0; col < 8; col++) {
                    int x = xOffset + (col * square);
                    int y = yOffset + (row * square);
                    boolean lightSquare = (row + col) % 2 == 0;
                    g.setColor(lightSquare ? BOARD_LIGHT : BOARD_DARK);
                    g.fillRect(x, y, square, square);

                    if (lastMove != null && row == lastMove.fromRow() && col == lastMove.fromCol()) {
                        g.setColor(HIGHLIGHT_FROM);
                        g.fillRect(x, y, square, square);
                    } else if (lastMove != null && row == lastMove.toRow() && col == lastMove.toCol()) {
                        g.setColor(HIGHLIGHT_TO);
                        g.fillRect(x, y, square, square);
                    }

                    Piece piece = board.getPiece(row, col);
                    if (piece != null) {
                        String text = pieceSymbol(piece);
                        int textWidth = metrics.stringWidth(text);
                        int textX = x + (square - textWidth) / 2;
                        int textY = y + ((square - metrics.getHeight()) / 2) + metrics.getAscent();

                        g.setColor(piece.color() == PieceColor.WHITE ? PIECE_BLACK : PIECE_WHITE);
                        g.drawString(text, textX + 1, textY + 1);
                        g.setColor(piece.color() == PieceColor.WHITE ? PIECE_WHITE : PIECE_BLACK);
                        g.drawString(text, textX, textY);
                    }
                }
            }

            drawCoordinates(g, square, xOffset, yOffset);
            g.dispose();
        }

        private void drawCoordinates(Graphics2D g, int square, int xOffset, int yOffset) {
            g.setFont(getFont().deriveFont(Font.PLAIN, Math.max(11f, square * 0.16f)));
            for (int col = 0; col < 8; col++) {
                char file = (char) ('a' + col);
                g.setColor(new Color(50, 50, 50, 170));
                g.drawString(String.valueOf(file), xOffset + (col * square) + (square - 8), yOffset + (8 * square) - 6);
            }
            for (int row = 0; row < 8; row++) {
                int rank = 8 - row;
                g.setColor(new Color(50, 50, 50, 170));
                g.drawString(String.valueOf(rank), xOffset + 4, yOffset + (row * square) + 14);
            }
        }
    }
}
