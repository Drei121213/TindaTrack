package tindatrack.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tindatrack.authentication.OwnerSession;
import tindatrack.core.SessionState;
import tindatrack.testing.IsolatedDatabase;

import static org.junit.jupiter.api.Assertions.*;

/** Product, import and H2-specific behaviour on a temporary H2 database (see IsolatedDatabase). */
class InventoryDatabaseTest {
    private ProductDao products;
    private ProductImportService importer;

    @BeforeAll
    static void useTemporaryDatabase() throws Exception {
        IsolatedDatabase.verify();
    }

    @BeforeEach
    void emptyProducts() throws Exception {
        IsolatedDatabase.execute("DELETE FROM products");
        SessionState sessions = new SessionState();
        OwnerSession owner = new OwnerSession(1, "Inventory test owner");
        sessions.begin(owner);
        products = new ProductDao(sessions, owner);
        importer = new ProductImportService(products);
    }

    @Test
    void productNamesIgnoreCapitalLettersLikeMySql() throws Exception {
        assertEquals(ProductDao.AddResult.ADDED,
                products.addProduct("Lucky Me Pancit Canton", new BigDecimal("15.00"), 10, null));
        assertEquals(ProductDao.AddResult.DUPLICATE_NAME,
                products.addProduct("lucky me pancit canton", new BigDecimal("16.00"), 5, null));
        assertEquals(1, products.findByName("PANCIT").size());
    }

    @Test
    void editAndDeleteWorkWithAndWithoutExpirationDate() throws Exception {
        products.addProduct("No date", new BigDecimal("5.00"), 3, null);
        products.addProduct("With date", new BigDecimal("6.00"), 4, LocalDate.of(2027, 1, 1));
        Product noDate = products.findByName("No date").getFirst();
        Product withDate = products.findByName("With date").getFirst();

        assertTrue(products.updateProduct(noDate, new BigDecimal("5.50"), 8, null));
        assertTrue(products.updateProduct(withDate, new BigDecimal("6.50"), 9, LocalDate.of(2027, 2, 1)));
        assertFalse(products.updateProduct(withDate, new BigDecimal("7.00"), 1, null),
                "an outdated snapshot must not overwrite newer values");

        Product updated = products.findByName("No date").getFirst();
        assertEquals(new BigDecimal("5.50"), updated.price());
        assertEquals(ProductDao.DeleteResult.DELETED, products.deleteProduct(updated));
        assertEquals(ProductDao.DeleteResult.STALE, products.deleteProduct(updated));
    }

    @Test
    void importAddsOnlyNewProductsInOneGo() throws Exception {
        products.addProduct("Sample Cola 290ml", new BigDecimal("20.00"), 24, null);
        List<ProductImportFile.Row> rows = ProductImportFile.parse(List.of(
                "name,price,stock_qty,expiration_date",
                "sample cola 290ml,21.00,5,",
                "Sample Rice 1kg,56.00,40,",
                "Sample Eggs (per piece),9.00,5,12/20/2026"));

        ProductImportService.Preview preview = importer.preview(rows);
        assertEquals(2, preview.toAdd().size());
        assertEquals(1, preview.toSkip().size());

        ProductImportService.Result result = importer.importNew(rows);
        assertEquals(2, result.added());
        assertEquals(1, result.skipped());
        assertEquals(3, products.findAll().size());
        assertEquals(new BigDecimal("20.00"), products.findByName("Sample Cola").getFirst().price(),
                "an existing product must not be changed by an import");

        ProductImportService.Result again = importer.importNew(rows);
        assertEquals(0, again.added());
        assertEquals(3, again.skipped());
    }

    @Test
    void builtInSampleImportsAllThirtyProducts() throws Exception {
        try (var in = getClass().getResourceAsStream("/tindatrack/samples/sample-products.csv")) {
            List<ProductImportFile.Row> rows = ProductImportFile.parse(
                    new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().toList());
            assertEquals(30, importer.importNew(rows).added());
            assertEquals(30, products.findAll().size());
        }
    }
}
