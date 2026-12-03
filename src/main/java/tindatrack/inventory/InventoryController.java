package tindatrack.inventory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import tindatrack.core.SessionState.AccessDeniedException;
import tindatrack.core.TableFormats;

/** Displays stored products and handles owner inventory actions. */
public final class InventoryController {

    @FXML private TableView<Product> productsTable;
    @FXML private TableColumn<Product, Number> productId;
    @FXML private TableColumn<Product, String> productName;
    @FXML private TableColumn<Product, BigDecimal> productPrice;
    @FXML private TableColumn<Product, Number> productStock;
    @FXML private TableColumn<Product, LocalDate> productExpiration;
    @FXML private Button addProductButton;
    @FXML private Button editProductButton;
    @FXML private Button deleteProductButton;
    @FXML private Button searchButton;
    @FXML private Button refreshButton;
    @FXML private Button importButton;
    @FXML private Button sampleButton;
    @FXML private TextField searchField;
    @FXML private Label statusLabel;
    @FXML private Label totalProductsValue;
    @FXML private Label lowStockValue;
    @FXML private Label expiringValue;

    /** A product with this many units or fewer is shown as "low stock". */
    static final int LOW_STOCK_LIMIT = tindatrack.core.DashboardDao.LOW_STOCK_LIMIT;
    /** Products that expire within this many days (or already expired) are flagged. */
    static final int EXPIRING_DAYS = tindatrack.core.DashboardDao.EXPIRING_DAYS;
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy");

    private ProductDao products;
    private String submittedSearch = "";
    private Integer selectedProductId;
    private boolean active;
    private Task<List<Product>> currentLoad;
    private Task<ProductDao.DeleteResult> deletion;
    private Task<?> importTask;
    private ProductImportService importer;

    /** Where the sample file is stored inside the app. */
    private static final String SAMPLE_RESOURCE = "/tindatrack/samples/sample-products.csv";
    /** Files bigger than this are refused before reading (1,000 products is far smaller). */
    private static final long MAX_IMPORT_BYTES = 2_000_000;

    @FXML
    private void initialize() {
        productsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        productId.setCellValueFactory(cell -> new ReadOnlyIntegerWrapper(cell.getValue().id()));
        productName.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().name()));
        productPrice.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().price()));
        productStock.setCellValueFactory(cell -> new ReadOnlyIntegerWrapper(cell.getValue().stockQuantity()));
        productExpiration.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(cell.getValue().expirationDate()));
        TableFormats.money(productPrice);
        TableFormats.text(productName);
        showStockAsTag(productStock);
        showExpirationAsTag(productExpiration);
        showRowNumbers(productId);
    }

    /**
     * The "#" column counts the rows on screen (1, 2, 3…) instead of showing the database ID.
     * It renumbers itself after deleting, searching or sorting. The real product ID is still
     * used internally to find, edit and delete products; it is just not displayed.
     */
    private void showRowNumbers(TableColumn<Product, Number> column) {
        column.setSortable(false);
        column.setCellFactory(value -> new TableCell<>() {
            @Override
            protected void updateItem(Number id, boolean empty) {
                super.updateItem(id, empty);
                showNumber();
            }

            @Override
            public void updateIndex(int index) {
                super.updateIndex(index);
                showNumber();
            }

            private void showNumber() {
                boolean blank = isEmpty() || getIndex() < 0 || getIndex() >= getTableView().getItems().size();
                setText(blank ? null : Integer.toString(getIndex() + 1));
            }
        });
    }

    /** Shows stock as a small rounded tag; low stock is orange. */
    private void showStockAsTag(TableColumn<Product, Number> column) {
        column.setCellFactory(value -> new TableCell<>() {
            @Override
            protected void updateItem(Number stock, boolean empty) {
                super.updateItem(stock, empty);
                setText(null);
                if (empty || stock == null) {
                    setGraphic(null);
                    return;
                }
                boolean low = stock.intValue() <= LOW_STOCK_LIMIT;
                Label tag = new Label(low ? stock + " · low" : stock.toString());
                tag.getStyleClass().add("pill");
                if (low) tag.getStyleClass().add("pill-warning");
                setGraphic(tag);
            }
        });
    }

    /** Shows the expiration date as a tag: red when expired or due within 7 days, grey when none. */
    private void showExpirationAsTag(TableColumn<Product, LocalDate> column) {
        column.setCellFactory(value -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(null);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                Label tag = new Label(date == null ? "No expiration" : DISPLAY_DATE.format(date));
                tag.getStyleClass().add("pill");
                if (date == null) {
                    tag.getStyleClass().add("pill-neutral");
                } else if (isExpiringSoon(date, LocalDate.now())) {
                    tag.getStyleClass().add("pill-danger");
                } else {
                    tag.getStyleClass().add("pill-neutral");
                }
                setGraphic(tag);
            }
        });
    }

    /** True when the date has passed or falls within the next EXPIRING_DAYS days. */
    static boolean isExpiringSoon(LocalDate date, LocalDate today) {
        return date != null && ChronoUnit.DAYS.between(today, date) <= EXPIRING_DAYS;
    }

    /** Updates the three summary cards. Only called with the full (unsearched) product list. */
    private void updateSummary(List<Product> all) {
        LocalDate today = LocalDate.now();
        long low = all.stream().filter(p -> p.stockQuantity() <= LOW_STOCK_LIMIT).count();
        long expiring = all.stream().filter(p -> isExpiringSoon(p.expirationDate(), today)).count();
        totalProductsValue.setText(String.valueOf(all.size()));
        lowStockValue.setText(String.valueOf(low));
        expiringValue.setText(String.valueOf(expiring));
    }

    public void configure(ProductDao products) {
        this.products = products;
        this.importer = new ProductImportService(products);
    }

    public void activate() {
        products.requireOwnerAccess();
        active = true;
        loadProducts("");
    }

    public void deactivate() {
        rememberSelection();
        active = false;
        if (currentLoad != null) {
            currentLoad.cancel();
            currentLoad = null;
        }
        productsTable.getItems().clear();
    }

    /** A submitted delete or import must finish before navigation or logout. */
    public boolean isDeleting() {
        return deletion != null || importTask != null;
    }

    private boolean isBusy() {
        return !active || currentLoad != null || deletion != null || importTask != null;
    }

    private void rememberSelection() {
        Product selected = productsTable.getSelectionModel().getSelectedItem();
        if (selected != null) selectedProductId = selected.id();
    }

    @FXML
    private void handleSearch() {
        submittedSearch = searchField.getText().strip();
        loadProducts("");
    }

    @FXML
    private void handleAddProduct() {
        if (isBusy()) return;
        openProductForm(null);
    }

    private void openProductForm(Product original) {
        String title = original == null ? "Add Product" : "Edit Product";
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/tindatrack/fxml/product-form.fxml"));
            Scene scene = new Scene(loader.load(), 500, 550);
            scene.getStylesheets().addAll(productsTable.getScene().getStylesheets());
            ProductFormController form = loader.getController();
            form.configure(products, original);

            Stage dialog = new Stage();
            dialog.initOwner(productsTable.getScene().getWindow());
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle("TindaTrack - " + title);
            dialog.setScene(scene);
            dialog.setMinWidth(420);
            dialog.setMinHeight(420);
            dialog.setOnCloseRequest(event -> {
                if (form.isSaving()) {
                    event.consume();
                }
            });
            dialog.showAndWait();
            if (!active) return;
            if (form.wasSaved()) {
                if (original == null) {
                    searchField.clear();
                    submittedSearch = "";
                }
                loadProducts(original == null ? "Product saved." : "Changes saved.");
            }
        } catch (IOException exception) {
            showStatus("Could not open " + title + ". Please try again.", true);
        }
    }

    /**
     * Loads the last submitted search on a background task while inventory actions
     * are disabled. Ordinary failures retain earlier rows; an ended session clears them.
     * @param successMessage optional completed-action message to retain during refresh
     */
    private void loadProducts(String successMessage) {
        if (!active || deletion != null || importTask != null) return;
        rememberSelection();
        if (currentLoad != null) currentLoad.cancel();
        String search = submittedSearch;
        showStatus(successMessage.isEmpty() ? "Loading products..."
                : successMessage + " Refreshing inventory...", false);
        productsTable.setPlaceholder(new Label("Loading products..."));
        setLoading(true);

        Task<List<Product>> task = new Task<>() {
            @Override
            protected List<Product> call() throws Exception {
                return search.isEmpty() ? products.findAll() : products.findByName(search);
            }
        };
        currentLoad = task;
        task.setOnSucceeded(event -> {
            if (!active || currentLoad != task) return;
            currentLoad = null;
            try {
                products.requireOwnerAccess();
                productsTable.getItems().setAll(task.getValue());
                if (search.isEmpty()) updateSummary(task.getValue());
                productsTable.sort();
                Product selected = productsTable.getItems().stream()
                        .filter(p -> selectedProductId != null && p.id() == selectedProductId)
                        .findFirst().orElse(null);
                productsTable.getSelectionModel().select(selected);
                selectedProductId = selected == null ? null : selected.id();
                if (selected != null) productsTable.scrollTo(selected);
                String emptyMessage = search.isEmpty() ? "No products to display yet." : "No products found.";
                productsTable.setPlaceholder(new Label(emptyMessage));
                showStatus(successMessage, false);
                setLoading(false);
            } catch (AccessDeniedException denied) {
                showAccessDenied(denied);
            }
        });
        task.setOnFailed(event -> {
            if (!active || currentLoad != task) return;
            currentLoad = null;
            if (task.getException() instanceof AccessDeniedException denied) {
                showAccessDenied(denied);
                return;
            } else {
                String message = !successMessage.isEmpty()
                        ? successMessage + " Could not refresh the inventory."
                        : search.isEmpty() ? "Could not load products. Please try again."
                        : "Search failed. Please try again.";
                if (!productsTable.getItems().isEmpty()) {
                    message += " Showing previous results.";
                }
                showStatus(message, true);
            }
            productsTable.setPlaceholder(new Label("Use Refresh to try again."));
            setLoading(false);
        });

        Thread worker = new Thread(task, "tindatrack-reload-products");
        worker.setDaemon(true);
        worker.start();
    }

    /** Keeps existing message text while distinguishing failures from normal progress. */
    private void showStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), error);
    }

    private void setLoading(boolean loading) {
        searchField.setDisable(loading);
        searchButton.setDisable(loading);
        refreshButton.setDisable(loading);
        addProductButton.setDisable(loading);
        editProductButton.setDisable(loading);
        deleteProductButton.setDisable(loading);
        importButton.setDisable(loading);
        sampleButton.setDisable(loading);
    }

    private void showAccessDenied(AccessDeniedException denied) {
        productsTable.getItems().clear();
        showStatus(denied.getMessage(), true);
        setLoading(true);
    }

    @FXML
    private void handleEditProduct() {
        if (isBusy()) return;
        Product selected = productsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showStatus("Select a product to edit.", true);
            return;
        }
        openProductForm(selected);
    }

    @FXML
    private void handleDeleteProduct() {
        if (isBusy()) return;
        Product selected = productsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showStatus("Select a product to delete.", true);
            return;
        }

        ButtonType delete = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete “" + selected.name() + "” from inventory?", delete, ButtonType.CANCEL);
        confirmation.initOwner(productsTable.getScene().getWindow());
        confirmation.setTitle("Delete Product");
        confirmation.setHeaderText("This product will be removed from inventory.");
        ((Button) confirmation.getDialogPane().lookupButton(delete)).setDefaultButton(false);
        ((Button) confirmation.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != delete) {
            return;
        }

        setLoading(true);
        showStatus("Deleting product...", false);
        Task<ProductDao.DeleteResult> task = new Task<>() {
            @Override
            protected ProductDao.DeleteResult call() throws Exception {
                return products.deleteProduct(selected);
            }
        };
        deletion = task;
        task.setOnSucceeded(event -> {
            deletion = null;
            if (!active) return;
            try {
                products.requireOwnerAccess();
            } catch (AccessDeniedException denied) {
                showAccessDenied(denied);
                return;
            }
            switch (task.getValue()) {
                case DELETED -> {
                    productsTable.getItems().remove(selected);
                    selectedProductId = null;
                    loadProducts("Product deleted.");
                }
                case STALE -> {
                    setLoading(false);
                    showStatus("This product changed or was removed. Refresh Inventory before trying again.", true);
                }
                case REFERENCED -> {
                    setLoading(false);
                    showStatus("This product cannot be deleted because another record references it.", true);
                }
            }
        });
        task.setOnFailed(event -> {
            deletion = null;
            if (!active) return;
            setLoading(false);
            String message = task.getException() instanceof AccessDeniedException denied
                    ? denied.getMessage() : "Product was not deleted. Please try again.";
            showStatus(message, true);
        });

        Thread worker = new Thread(task, "tindatrack-delete-product");
        worker.setDaemon(true);
        worker.start();
    }

    // ---------------------------------------------------------------------------------
    // Import Products and Download sample CSV
    // ---------------------------------------------------------------------------------

    /**
     * Step 1: pick a CSV file and check every row (no database yet).
     * Step 2: ask the database which products are new (background thread).
     * Step 3: show the confirmation; on "Import", save all new products together.
     */
    @FXML
    private void handleImportProducts() {
        if (isBusy()) return;
        FileChooser chooser = csvChooser("Choose a product CSV file");
        File file = chooser.showOpenDialog(productsTable.getScene().getWindow());
        if (file == null) return;

        List<ProductImportFile.Row> rows;
        try {
            if (file.length() > MAX_IMPORT_BYTES) {
                showImportProblems(file.getName(), List.of("The file is too large. Import at most "
                        + ProductImportFile.MAX_PRODUCTS + " products at a time."));
                return;
            }
            rows = ProductImportFile.read(file.toPath());
        } catch (ProductImportFile.InvalidFileException invalid) {
            showImportProblems(file.getName(), invalid.problems());
            return;
        } catch (IOException unreadable) {
            showStatus("Could not read " + file.getName() + ". Close it in Excel and try again.", true);
            return;
        }

        setLoading(true);
        showStatus("Checking " + rows.size() + " products...", false);
        Task<ProductImportService.Preview> task = new Task<>() {
            @Override
            protected ProductImportService.Preview call() throws Exception {
                return importer.preview(rows);
            }
        };
        importTask = task;
        task.setOnSucceeded(event -> {
            importTask = null;
            if (!active) return;
            setLoading(false);
            showStatus("", false);
            confirmImport(task.getValue());
        });
        task.setOnFailed(event -> {
            importTask = null;
            if (!active) return;
            setLoading(false);
            showStatus(task.getException() instanceof AccessDeniedException denied ? denied.getMessage()
                    : "Could not check the products. Nothing was imported. Please try again.", true);
        });
        start(task, "tindatrack-import-preview");
    }

    private void confirmImport(ProductImportService.Preview preview) {
        int newCount = preview.toAdd().size();
        int skipCount = preview.toSkip().size();
        if (newCount == 0) {
            Alert nothing = styled(new Alert(Alert.AlertType.INFORMATION));
            nothing.setTitle("Import Products");
            nothing.setHeaderText("Nothing to import.");
            nothing.setContentText("All " + skipCount + " products in this file are already in your inventory.");
            nothing.showAndWait();
            return;
        }

        ButtonType importType = new ButtonType("Import", ButtonBar.ButtonData.OK_DONE);
        Alert confirmation = styled(new Alert(Alert.AlertType.CONFIRMATION, "", importType, ButtonType.CANCEL));
        confirmation.setTitle("Import Products");
        confirmation.setHeaderText(newCount + (newCount == 1 ? " new product" : " new products") + " will be added.");
        StringBuilder details = new StringBuilder();
        if (skipCount == 0) {
            details.append("None of these products are in your inventory yet.");
        } else {
            details.append(skipCount).append(skipCount == 1 ? " product is" : " products are")
                    .append(" already in your inventory and will be skipped (not changed):\n");
            int shown = 0;
            for (ProductImportFile.Row row : preview.toSkip()) {
                if (shown == 10) {
                    details.append("  …and ").append(skipCount - shown).append(" more\n");
                    break;
                }
                details.append("  • ").append(row.name()).append('\n');
                shown++;
            }
        }
        confirmation.setContentText(details.toString().strip());
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != importType) {
            showStatus("Import canceled. No products were added.", false);
            return;
        }
        runImport(preview.toAdd());
    }

    private void runImport(List<ProductImportFile.Row> rows) {
        setLoading(true);
        showStatus("Importing " + rows.size() + " products...", false);
        Task<ProductImportService.Result> task = new Task<>() {
            @Override
            protected ProductImportService.Result call() throws Exception {
                return importer.importNew(rows);
            }
        };
        importTask = task;
        task.setOnSucceeded(event -> {
            importTask = null;
            if (!active) return;
            ProductImportService.Result result = task.getValue();
            String message = "Imported " + result.added() + (result.added() == 1 ? " product." : " products.");
            if (result.skipped() > 0) message += " " + result.skipped() + " skipped (already in inventory).";
            loadProducts(message);
        });
        task.setOnFailed(event -> {
            importTask = null;
            if (!active) return;
            setLoading(false);
            showStatus(task.getException() instanceof AccessDeniedException denied ? denied.getMessage()
                    : "Import failed. No products were added. Please try again.", true);
        });
        start(task, "tindatrack-import-products");
    }

    private void showImportProblems(String fileName, List<String> problems) {
        Alert alert = styled(new Alert(Alert.AlertType.ERROR));
        alert.setTitle("Import Products");
        alert.setHeaderText("Nothing was imported. Please fix " + fileName + ":");
        alert.setContentText(String.join("\n", problems));
        alert.setResizable(true);
        alert.getDialogPane().setMinWidth(560);
        alert.showAndWait();
        showStatus("Nothing was imported. Fix the file and try again.", true);
    }

    /** Saves a copy of the built-in sample CSV wherever the owner chooses. */
    @FXML
    private void handleDownloadSample() {
        if (isBusy()) return;
        FileChooser chooser = csvChooser("Save the sample product file");
        chooser.setInitialFileName("TindaTrack-sample-products.csv");
        File target = chooser.showSaveDialog(productsTable.getScene().getWindow());
        if (target == null) return;
        try (InputStream sample = getClass().getResourceAsStream(SAMPLE_RESOURCE)) {
            if (sample == null) throw new IOException("The sample file is missing from the app.");
            Files.copy(sample, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            showStatus("Sample saved to " + target + ". Edit it in Excel if you like, then use Import Products.", false);
        } catch (IOException failed) {
            showStatus("Could not save the sample file. Choose another folder and try again.", true);
        }
    }

    private static FileChooser csvChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files (*.csv)", "*.csv"));
        Path documents = Path.of(System.getProperty("user.home"), "Documents");
        if (Files.isDirectory(documents)) chooser.setInitialDirectory(documents.toFile());
        return chooser;
    }

    /** Gives a dialog the app's colours and the main window as its owner. */
    private Alert styled(Alert alert) {
        alert.initOwner(productsTable.getScene().getWindow());
        alert.getDialogPane().getStylesheets().addAll(productsTable.getScene().getStylesheets());
        return alert;
    }

    private static void start(Task<?> task, String threadName) {
        Thread worker = new Thread(task, threadName);
        worker.setDaemon(true);
        worker.start();
    }

    @FXML
    private void handleRefresh() {
        loadProducts("");
    }

}
