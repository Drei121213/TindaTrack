package tindatrack.inventory;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/** Offline tests use invented examples, never the store owner's private CSV. */
class ProductImportFileTest {
    private static final String HEADER = "name,price,stock_qty,expiration_date";

    @Test
    void preservesQuotedNamesAndExactDecimalValues() {
        var row = parse("\"Sample's drink, \"\"large\"\" — blue\",12.50,30,2028-02-29").getFirst();
        assertEquals("Sample's drink, \"large\" — blue", row.name());
        assertEquals(new BigDecimal("12.50"), row.price());
        assertEquals(30, row.stock());
        assertEquals(LocalDate.of(2028, 2, 29), row.expiration());
        assertEquals(List.of(row), parse(ProductImportFile.csv(row)));
    }

    @Test
    void acceptsExplicitNullZeroStockAndSchemaLimits() {
        var row = parse("Sample,99999999.99,2147483647,NULL").getFirst();
        assertNull(row.expiration());
        assertEquals(Integer.MAX_VALUE, row.stock());
        assertEquals(new BigDecimal("99999999.99"), row.price());
        var zero = parse("Sample,1,0,NULL").getFirst();
        assertEquals(0, zero.stock());
        assertEquals(new BigDecimal("1.00"), zero.price());
    }

    // ---------- Friendlier rules for files edited in Excel ----------

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankExpirationMeansNoExpiration(String date) {
        assertNull(parse("Sample,1,1," + date).getFirst().expiration());
    }

    @Test
    void acceptsExcelStyleMonthDayYearDates() {
        assertEquals(LocalDate.of(2027, 12, 31), parse("Sample,1,1,12/31/2027").getFirst().expiration());
        assertEquals(LocalDate.of(2027, 3, 5), parse("Sample,1,1,3/5/2027").getFirst().expiration());
    }

    @Test
    void acceptsPesoSignAndThousandsCommas() {
        assertEquals(new BigDecimal("15.00"), parse("Sample,₱15,1,NULL").getFirst().price());
        assertEquals(new BigDecimal("1200.00"), parse("Sample,\"1,200.00\",1,NULL").getFirst().price());
        assertEquals(new BigDecimal("1234567.50"), parse("Sample,\"₱1,234,567.5\",1,NULL").getFirst().price());
    }

    @Test
    void acceptsHeaderInAnyCapitalizationAndSkipsBlankRows() {
        var rows = ProductImportFile.parse(List.of("Name,PRICE,Stock_Qty,Expiration_Date",
                "Sample A,1,1,", "", ",,,", "Sample B,2,2,"));
        assertEquals(2, rows.size());
    }

    // ---------- Rejected values ----------

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "-1", "1.234", "1e2", "100000000.00", "NaN", " 2", "12,00", "₱", "P15"})
    void rejectsInvalidPrices(String price) {
        assertThrows(IllegalArgumentException.class, () -> parse("Sample," + price + ",1,NULL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-1", "1.5", "2147483648", "1e2", " 2"})
    void rejectsMissingOrInvalidStock(String stock) {
        assertThrows(IllegalArgumentException.class, () -> parse("Sample,1," + stock + ",NULL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"N/A", "null", "2027-02-29", "2028-04-31", "05-29-2028", "2028-1-01",
            "31/12/2027", "2/30/2027", "12/31/27"})
    void rejectsInvalidDates(String date) {
        assertThrows(IllegalArgumentException.class, () -> parse("Sample,1,1," + date));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Sample,1,1", "Sample,1,1,NULL,extra", "\"Sample,1,1,NULL",
            "Sa\"mple,1,1,NULL", "\"Sample\"x,1,1,NULL", ",1,1,NULL", " Sample,1,1,NULL"})
    void rejectsMalformedRows(String line) {
        assertThrows(IllegalArgumentException.class, () -> parse(line));
    }

    @Test
    void rejectsDuplicateNamesIgnoringCaseAndReportsLineNumber() {
        var failure = assertThrows(ProductImportFile.InvalidFileException.class, () ->
                ProductImportFile.parse(List.of(HEADER, "Sample,1,1,NULL", "SAMPLE,2,2,NULL")));
        assertTrue(failure.getMessage().contains("line 3"));
        assertEquals(List.of("Row 3: same product name as row 2."), failure.problems());
        assertFalse(failure.getMessage().contains("SAMPLE"));
    }

    @Test
    void reportsEveryProblemAtOnceUpToTheLimit() {
        var failure = assertThrows(ProductImportFile.InvalidFileException.class, () ->
                ProductImportFile.parse(List.of(HEADER, "Good,1,1,", "Bad price,abc,1,", "Bad stock,1,,")));
        assertEquals(2, failure.problems().size());
        assertTrue(failure.problems().get(0).startsWith("Row 3: price"));
        assertTrue(failure.problems().get(1).startsWith("Row 4: stock"));

        List<String> lines = new ArrayList<>(List.of(HEADER));
        for (int i = 0; i < 25; i++) lines.add("Bad " + i + ",x,1,");
        var many = assertThrows(ProductImportFile.InvalidFileException.class, () -> ProductImportFile.parse(lines));
        assertEquals(ProductImportFile.MAX_REPORTED_PROBLEMS + 1, many.problems().size());
        assertEquals("…and 5 more.", many.problems().getLast());
    }

    @Test
    void limitsOneImportToOneThousandProducts() {
        List<String> lines = new ArrayList<>(List.of(HEADER));
        for (int i = 0; i < ProductImportFile.MAX_PRODUCTS; i++) lines.add("Sample " + i + ",1,1,");
        assertEquals(ProductImportFile.MAX_PRODUCTS, ProductImportFile.parse(lines).size());
        lines.add("One too many,1,1,");
        assertThrows(ProductImportFile.InvalidFileException.class, () -> ProductImportFile.parse(lines));
    }

    @Test
    void requiresHeaderAndAtLeastOneProduct() {
        assertThrows(IllegalArgumentException.class, () -> ProductImportFile.parse(List.of()));
        assertThrows(IllegalArgumentException.class, () -> ProductImportFile.parse(List.of(HEADER)));
        assertThrows(IllegalArgumentException.class, () -> ProductImportFile.parse(List.of(HEADER, ",,,")));
        assertThrows(IllegalArgumentException.class, () -> ProductImportFile.parse(List.of("name,price")));
        assertEquals(1, ProductImportFile.parse(List.of("\uFEFF" + HEADER, "Sample,1,1,NULL")).size());
    }

    @Test
    void enforcesNameLengthAndRejectsControlCharacters() {
        assertEquals(150, parse("a".repeat(150) + ",1,1,NULL").getFirst().name().length());
        assertThrows(IllegalArgumentException.class, () -> parse("a".repeat(151) + ",1,1,NULL"));
        assertThrows(IllegalArgumentException.class, () -> parse("Sam\tple,1,1,NULL"));
    }

    @Test
    void builtInSampleFileIsValid() throws Exception {
        try (InputStream sample = getClass().getResourceAsStream("/tindatrack/samples/sample-products.csv")) {
            assertNotNull(sample, "sample-products.csv must be packaged with the app");
            String text = new String(sample.readAllBytes(), StandardCharsets.UTF_8);
            var rows = ProductImportFile.parse(text.lines().toList());
            assertEquals(30, rows.size());
            assertTrue(rows.stream().allMatch(row -> row.name().startsWith("Sample ")));
        }
    }

    private static List<ProductImportFile.Row> parse(String row) {
        return ProductImportFile.parse(List.of(HEADER, row));
    }
}
