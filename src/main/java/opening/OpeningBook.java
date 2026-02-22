package opening;

import autonomy.UciMoveCodec;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import model.Board;
import model.Move;
import strategy.PlayStyle;

public class OpeningBook {
    private final List<BookEntry> entries;
    private final int maxBookPly;

    public OpeningBook(List<BookEntry> entries, int maxBookPly) {
        this.entries = List.copyOf(entries);
        this.maxBookPly = Math.max(0, maxBookPly);
    }

    public static OpeningBook loadOrDefault(Path path) {
        if (path != null && Files.exists(path)) {
            try {
                String json = Files.readString(path, StandardCharsets.UTF_8);
                PersistedOpeningBook persisted = new Gson().fromJson(json, PersistedOpeningBook.class);
                OpeningBook parsed = fromPersisted(persisted);
                if (!parsed.entries().isEmpty()) {
                    return parsed;
                }
            } catch (IOException | JsonSyntaxException | IllegalArgumentException ignored) {
                // Fall back to defaults when parsing fails.
            }
        }
        return defaults();
    }

    public Move chooseBookMove(Board board, String movesUci, PlayStyle style) {
        if (board == null || maxBookPly <= 0) {
            return null;
        }

        int ply = UciMoveCodec.plyCount(movesUci);
        if (ply >= maxBookPly) {
            return null;
        }

        String normalizedMoves = normalizeMoves(movesUci);
        List<BookEntry> candidates = new ArrayList<>();
        for (BookEntry entry : entries) {
            if (entry.movePrefix().equals(normalizedMoves) && entry.matchesStyle(style)) {
                candidates.add(entry);
            }
        }

        if (candidates.isEmpty()) {
            return null;
        }

        candidates.sort((a, b) -> Integer.compare(b.priority(), a.priority()));
        for (BookEntry candidate : candidates) {
            try {
                return UciMoveCodec.parseUci(board, candidate.moveUci());
            } catch (IllegalArgumentException ignored) {
                // Continue until a legal candidate is found.
            }
        }
        return null;
    }

    public List<BookEntry> entries() {
        return entries;
    }

    public int maxBookPly() {
        return maxBookPly;
    }

    public static OpeningBook defaults() {
        List<BookEntry> defaults = List.of(
                entry("", "e2e4", 100, "BALANCED", "AGGRESSIVE", "POSITIONAL"),
                entry("", "d2d4", 94, "BALANCED", "SOLID", "POSITIONAL"),
                entry("", "g1f3", 88, "SOLID", "POSITIONAL"),
                entry("", "c2c4", 86, "POSITIONAL"),

                entry("e2e4", "c7c5", 100, "AGGRESSIVE", "BALANCED"),
                entry("e2e4", "e7e5", 97, "BALANCED", "POSITIONAL"),
                entry("e2e4", "e7e6", 93, "SOLID"),
                entry("e2e4", "c7c6", 90, "SOLID"),

                entry("d2d4", "d7d5", 100, "BALANCED", "SOLID", "POSITIONAL"),
                entry("d2d4", "g8f6", 96, "BALANCED", "AGGRESSIVE"),
                entry("d2d4", "f7f5", 90, "AGGRESSIVE"),

                entry("c2c4", "e7e5", 100, "BALANCED", "AGGRESSIVE"),
                entry("c2c4", "g8f6", 97, "SOLID", "POSITIONAL"),
                entry("c2c4", "c7c5", 93, "BALANCED"),

                entry("g1f3", "d7d5", 99, "BALANCED", "SOLID"),
                entry("g1f3", "g8f6", 96, "BALANCED", "POSITIONAL"),

                entry("e2e4 e7e5", "g1f3", 100, "BALANCED", "AGGRESSIVE", "POSITIONAL"),
                entry("e2e4 e7e5 g1f3", "b8c6", 100, "BALANCED", "AGGRESSIVE", "SOLID", "POSITIONAL"),
                entry("e2e4 e7e5 g1f3 b8c6", "f1c4", 98, "BALANCED", "POSITIONAL"),
                entry("e2e4 e7e5 g1f3 b8c6 f1c4", "g8f6", 96, "BALANCED", "SOLID"),

                entry("e2e4 c7c5", "g1f3", 100, "BALANCED", "AGGRESSIVE"),
                entry("e2e4 c7c5 g1f3", "d7d6", 98, "BALANCED", "SOLID"),
                entry("e2e4 c7c5 g1f3 d7d6", "d2d4", 99, "BALANCED", "AGGRESSIVE"),
                entry("e2e4 c7c5 g1f3 d7d6 d2d4", "c5d4", 99, "BALANCED", "AGGRESSIVE", "SOLID"),
                entry("e2e4 c7c5 g1f3 d7d6 d2d4 c5d4", "f3d4", 99, "BALANCED", "AGGRESSIVE"),

                entry("d2d4 d7d5", "c2c4", 100, "BALANCED", "POSITIONAL"),
                entry("d2d4 d7d5 c2c4", "e7e6", 98, "SOLID", "BALANCED"),
                entry("d2d4 d7d5 c2c4 e7e6", "b1c3", 96, "BALANCED", "POSITIONAL"),

                entry("d2d4 g8f6", "c2c4", 100, "BALANCED", "POSITIONAL"),
                entry("d2d4 g8f6 c2c4", "g7g6", 98, "AGGRESSIVE", "BALANCED"),
                entry("d2d4 g8f6 c2c4 g7g6", "b1c3", 97, "BALANCED", "POSITIONAL"),

                entry("c2c4 e7e5", "b1c3", 98, "POSITIONAL", "BALANCED"),
                entry("c2c4 e7e5 b1c3", "g8f6", 95, "BALANCED", "SOLID"),
                entry("c2c4 e7e5 b1c3 g8f6", "g2g3", 93, "POSITIONAL", "SOLID")
        );
        return new OpeningBook(defaults, 18);
    }

    private static BookEntry entry(String prefix, String move, int priority, String... styles) {
        List<PlayStyle> parsedStyles = new ArrayList<>();
        for (String style : styles) {
            parsedStyles.add(PlayStyle.parseOrDefault(style, PlayStyle.BALANCED));
        }
        return new BookEntry(normalizeMoves(prefix), move.toLowerCase(Locale.ROOT), priority, parsedStyles);
    }

    private static OpeningBook fromPersisted(PersistedOpeningBook persisted) {
        if (persisted == null || persisted.entries == null) {
            return new OpeningBook(Collections.emptyList(), 0);
        }

        int maxPly = persisted.maxBookPly == null ? 18 : persisted.maxBookPly;
        List<BookEntry> parsed = new ArrayList<>();
        for (PersistedEntry raw : persisted.entries) {
            if (raw == null || raw.move == null || raw.move.isBlank()) {
                continue;
            }
            String prefix = normalizeMoves(raw.moves);
            String move = raw.move.trim().toLowerCase(Locale.ROOT);
            int priority = raw.priority == null ? 100 : raw.priority;
            List<PlayStyle> styles = new ArrayList<>();
            if (raw.styles != null && !raw.styles.isEmpty()) {
                for (String style : raw.styles) {
                    styles.add(PlayStyle.parseOrDefault(style, PlayStyle.BALANCED));
                }
            }
            parsed.add(new BookEntry(prefix, move, priority, styles));
        }

        return new OpeningBook(parsed, maxPly);
    }

    private static String normalizeMoves(String moves) {
        if (moves == null || moves.isBlank()) {
            return "";
        }
        return String.join(" ", moves.trim().toLowerCase(Locale.ROOT).split("\\s+"));
    }

    public record BookEntry(
            String movePrefix,
            String moveUci,
            int priority,
            List<PlayStyle> styles) {

        public BookEntry {
            movePrefix = normalizeMoves(movePrefix);
            if (moveUci == null || moveUci.isBlank()) {
                throw new IllegalArgumentException("Book move must not be blank");
            }
            moveUci = moveUci.trim().toLowerCase(Locale.ROOT);
            styles = styles == null ? Collections.emptyList() : List.copyOf(styles);
        }

        public boolean matchesStyle(PlayStyle style) {
            return styles.isEmpty() || styles.contains(style);
        }
    }

    private static final class PersistedOpeningBook {
        private Integer maxBookPly;
        private List<PersistedEntry> entries;
    }

    private static final class PersistedEntry {
        private String moves;
        private String move;
        private Integer priority;
        private List<String> styles;
    }
}

