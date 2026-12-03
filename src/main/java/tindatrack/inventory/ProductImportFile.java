package tindatrack.inventory;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a four-column product CSV (name, price, stock_qty, expiration_date).
 * It only reads and checks the file; it never connects to a database.
 *
 * <p>Accepted values, chosen so a file edited in Excel works:</p>
 * <ul>
 *   <li>Header: the four column names in this order, any capitalization.</li>
 *   <li>Price: 15, 15.5, 15.50, ₱15.00 or 1,200.00 (at most two decimals).</li>
 *   <li>Stock: a whole number, 0 or more (required).</li>
 *   <li>Expiration: YYYY-MM-DD, M/D/YYYY (Excel style), or blank / NULL for no expiration.</li>
 *   <li>Completely blank rows (including ",,,") are ignored.</li>
 * </ul>
 * Every row is checked first; if any row is wrong, nothing is imported and up to
 * {@link #MAX_REPORTED_PROBLEMS} problems are reported together.
 */
public final class ProductImportFile {
    public record Row(String name, BigDecimal price, int stock, LocalDate expiration) { }

    /** Thrown when the file cannot be imported; {@link #problems()} lists what to fix. */
    public static final class InvalidFileException extends IllegalArgumentException {
        private final List<String> problems;

        InvalidFileException(String message, List<String> problems) {
            super(message);
            this.problems = List.copyOf(problems);
        }

        /** Human-readable problems such as "Row 5: price must be a number like 15.00." */
        public List<String> problems() {
            return problems;
        }
    }

    public static final String HEADER = "name,price,stock_qty,expiration_date";
    /** One import may contain at most this many products. */
    public static final int MAX_PRODUCTS = 1000;
    /** At most this many problems are listed at once. */
    public static final int MAX_REPORTED_PROBLEMS = 20;

    private static final Pattern PLAIN_PRICE = Pattern.compile("[0-9]+(?:\\.[0-9]{1,2})?");
    private static final Pattern GROUPED_PRICE = Pattern.compile("[0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]{1,2})?");
    private static final Pattern SLASH_DATE = Pattern.compile("([0-9]{1,2})/([0-9]{1,2})/([1-9][0-9]{3})");

    private ProductImportFile() { }

    /**
     * Reads the file as UTF-8. If it is not valid UTF-8 (Excel's plain "CSV" format on
     * Windows), it is read as Windows-1252 instead.
     */
    public static List<Row> read(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException notUtf8) {
            text = new String(bytes, Charset.forName("windows-1252"));
        }
        return parse(text.lines().toList());
    }

    static List<Row> parse(List<String> lines) {
        if (lines.isEmpty() || !isHeader(lines.getFirst())) {
            throw invalid(List.of("Row 1: the first row must be the header " + HEADER + "."), 1);
        }
        List<Row> rows = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        int firstBadLine = 0;
        int totalProblems = 0;
        Map<String, Integer> firstRowOfName = new HashMap<>();

        for (int i = 1; i < lines.size(); i++) {
            int rowNumber = i + 1; // the header is row 1, like in Excel
            String line = lines.get(i);
            if (line.replace(",", "").isBlank()) continue; // blank row

            String problem;
            try {
                Row row = parseRow(line);
                Integer earlier = firstRowOfName.putIfAbsent(row.name().toLowerCase(Locale.ROOT), rowNumber);
                if (earlier != null) {
                    throw new IllegalArgumentException("same product name as row " + earlier + ".");
                }
                rows.add(row);
                continue;
            } catch (IllegalArgumentException wrong) {
                problem = "Row " + rowNumber + ": " + wrong.getMessage();
            }
            totalProblems++;
            if (firstBadLine == 0) firstBadLine = rowNumber;
            if (problems.size() < MAX_REPORTED_PROBLEMS) problems.add(problem);
        }

        if (totalProblems > problems.size()) {
            problems.add("…and " + (totalProblems - problems.size()) + " more.");
        }
        if (!problems.isEmpty()) throw invalid(problems, firstBadLine);
        if (rows.isEmpty()) throw invalid(List.of("The file has no products under the header row."), 1);
        if (rows.size() > MAX_PRODUCTS) {
            throw invalid(List.of("The file has " + rows.size() + " products. Import at most "
                    + MAX_PRODUCTS + " at a time; split it into smaller files."), 1);
        }
        return List.copyOf(rows);
    }

    /** Checks one row. Messages never repeat the row's values. */
    private static Row parseRow(String line) {
        List<String> fields = fields(line);
        if (fields.size() != 4) {
            throw new IllegalArgumentException("expected 4 columns (name, price, stock, expiration) but found "
                    + fields.size() + ".");
        }
        String name = fields.get(0);
        if (name.isBlank()) throw new IllegalArgumentException("product name is missing.");
        if (!name.equals(name.strip())) {
            throw new IllegalArgumentException("product name starts or ends with a space.");
        }
        if (name.codePointCount(0, name.length()) > 150) {
            throw new IllegalArgumentException("product name is longer than 150 characters.");
        }
        if (name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("product name contains a tab or other hidden character.");
        }

        BigDecimal price = parsePrice(fields.get(1));

        String stockText = fields.get(2);
        if (stockText.isEmpty()) throw new IllegalArgumentException("stock is missing.");
        if (!stockText.matches("[0-9]+")) {
            throw new IllegalArgumentException("stock must be a whole number, 0 or more.");
        }
        int stock;
        try {
            stock = Integer.parseInt(stockText);
        } catch (NumberFormatException tooLarge) {
            throw new IllegalArgumentException("stock is too large.");
        }

        LocalDate expiration = parseDate(fields.get(3));
        return new Row(name, price, stock, expiration);
    }

    private static BigDecimal parsePrice(String text) {
        if (text.isEmpty()) throw new IllegalArgumentException("price is missing.");
        String value = text.startsWith("₱") ? text.substring(1) : text;
        if (GROUPED_PRICE.matcher(value).matches()) {
            value = value.replace(",", "");
        } else if (!PLAIN_PRICE.matcher(value).matches()) {
            throw new IllegalArgumentException("price must be a number like 15.00 (at most two decimals).");
        }
        BigDecimal price = new BigDecimal(value);
        if (price.signum() <= 0) throw new IllegalArgumentException("price must be more than 0.");
        if (price.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new IllegalArgumentException("price is too large.");
        }
        return price.setScale(2);
    }

    /** Blank or NULL means no expiration. */
    private static LocalDate parseDate(String text) {
        if (text.isBlank() || text.equals("NULL")) return null;
        Matcher slash = SLASH_DATE.matcher(text);
        try {
            if (slash.matches()) {
                return LocalDate.of(Integer.parseInt(slash.group(3)),
                        Integer.parseInt(slash.group(1)), Integer.parseInt(slash.group(2)));
            }
            return ExpirationDates.parseOptional(text);
        } catch (java.time.DateTimeException wrong) { // includes DateTimeParseException
            throw new IllegalArgumentException("expiration must be a real date written as YYYY-MM-DD"
                    + " or MM/DD/YYYY, or left blank.");
        }
    }

    private static boolean isHeader(String line) {
        try {
            List<String> names = fields(line.replace("\uFEFF", "")).stream()
                    .map(name -> name.strip().toLowerCase(Locale.ROOT)).toList();
            return names.equals(List.of(HEADER.split(",")));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    /** Keeps the old one-line message (used by the command-line tool) plus the full problem list. */
    private static InvalidFileException invalid(List<String> problems, int line) {
        return new InvalidFileException("CSV line " + line + " is invalid: " + problems.getFirst(), problems);
    }

    /** Single-line CSV with quoted commas and doubled quotes; multiline names are rejected. */
    private static List<String> fields(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        boolean closedQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') { value.append('"'); i++; }
                    else { quoted = false; closedQuote = true; }
                } else value.append(c);
            } else if (c == ',') {
                result.add(value.toString()); value.setLength(0); closedQuote = false;
            } else if (c == '"' && value.isEmpty() && !closedQuote) {
                quoted = true;
            } else {
                if (closedQuote || c == '"') throw new IllegalArgumentException("a quotation mark (\") is misplaced.");
                value.append(c);
            }
        }
        if (quoted) throw new IllegalArgumentException("a quotation mark (\") is not closed.");
        result.add(value.toString());
        return result;
    }

    public static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    public static String csv(Row row) {
        return csv(row.name()) + "," + row.price().toPlainString() + "," + row.stock() + ","
                + (row.expiration() == null ? "NULL" : row.expiration());
    }
}
