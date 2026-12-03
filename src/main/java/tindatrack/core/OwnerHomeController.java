package tindatrack.core;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Consumer;
import javafx.concurrent.Task;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import tindatrack.core.OwnerNavigationController.Destination;
import tindatrack.core.SessionState.AccessDeniedException;

/**
 * Owner dashboard: a time-of-day greeting, four summary cards and four short lists
 * (expiring soon, low stock, biggest utang balances, recent utang and payments).
 * Everything is read on a background thread so the window never freezes.
 */
public class OwnerHomeController {
    @FXML private Label ownerGreeting;
    @FXML private Label dateLabel;
    @FXML private Label totalProducts;
    @FXML private Label lowStockNote;
    @FXML private Label totalCredits;
    @FXML private Label customersWithUtang;
    @FXML private Label customersNote;
    @FXML private Label expiringProducts;
    @FXML private Label dashboardRange;
    @FXML private Label dashboardStatus;
    @FXML private Button dashboardRefreshButton;
    @FXML private VBox expiringList;
    @FXML private VBox lowStockList;
    @FXML private VBox balancesList;
    @FXML private VBox activityList;

    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy");
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a");

    /** Summary (original three totals) and details (everything new), loaded together. */
    private record Loaded(DashboardSummary summary, DashboardDetails details) { }

    private DashboardDao dashboard;
    private String firstName = "";
    private Consumer<Destination> navigate = destination -> { };
    private boolean active;
    private Task<Loaded> currentLoad;

    /** Kept for older callers; the "View" links do nothing without a navigation callback. */
    public void configure(String ownerName, DashboardDao dashboard) {
        configure(ownerName, dashboard, destination -> { });
    }

    /**
     * @param ownerName the signed-in owner's full name; the greeting uses the first word
     * @param navigate  opens another owner page when a "View" link is clicked
     */
    public void configure(String ownerName, DashboardDao dashboard, Consumer<Destination> navigate) {
        String trimmed = ownerName == null ? "" : ownerName.strip();
        this.firstName = trimmed.isEmpty() ? "" : trimmed.split("\\s+")[0];
        this.dashboard = dashboard;
        this.navigate = navigate;
        updateGreeting();
    }

    public void activate() {
        dashboard.requireOwnerAccess();
        active = true;
        updateGreeting();
        loadSummary();
    }

    public void deactivate() {
        active = false;
        if (currentLoad != null) {
            currentLoad.cancel();
            currentLoad = null;
        }
        clearTotals();
    }

    /** "Magandang umaga / hapon / gabi" depending on the current time, plus today's date. */
    private void updateGreeting() {
        LocalTime now = LocalTime.now();
        String partOfDay = now.isBefore(LocalTime.NOON) ? "umaga"
                : now.isBefore(LocalTime.of(18, 0)) ? "hapon" : "gabi";
        ownerGreeting.setText("Magandang " + partOfDay + (firstName.isEmpty() ? "!" : ", " + firstName + "!"));
        dateLabel.setText(LONG_DATE.format(LocalDate.now()) + " · Here's how your store is doing.");
    }

    @FXML
    private void loadSummary() {
        if (!active || currentLoad != null) return;
        clearTotals();
        dashboardRefreshButton.setDisable(true);
        showStatus("Loading store summary...", false);
        LocalDate today = LocalDate.now();
        Task<Loaded> task = new Task<>() {
            @Override protected Loaded call() throws Exception {
                return new Loaded(dashboard.readSummary(today), dashboard.readDetails(today));
            }
        };
        currentLoad = task;
        task.setOnSucceeded(event -> {
            if (!active || currentLoad != task) return;
            currentLoad = null;
            try {
                dashboard.requireOwnerAccess();
                show(task.getValue(), today);
                showStatus("", false);
                dashboardRefreshButton.setDisable(false);
            } catch (AccessDeniedException denied) {
                clearTotals();
                showStatus(denied.getMessage(), true);
            }
        });
        task.setOnFailed(event -> {
            if (!active || currentLoad != task) return;
            currentLoad = null;
            clearTotals();
            boolean ended = task.getException() instanceof AccessDeniedException;
            showStatus(ended ? task.getException().getMessage()
                    : "Cannot load the store summary. Please try again.", true);
            dashboardRefreshButton.setDisable(ended);
        });
        Thread worker = new Thread(task, "tindatrack-dashboard-summary");
        worker.setDaemon(true);
        worker.start();
    }

    private void show(Loaded loaded, LocalDate today) {
        DashboardSummary summary = loaded.summary();
        DashboardDetails details = loaded.details();

        totalProducts.setText(Long.toString(summary.totalProducts()));
        lowStockNote.setText(details.lowStockCount() == 0 ? "None low on stock"
                : details.lowStockCount() + " low on stock");
        totalCredits.setText(peso(summary.totalCredits()));
        customersWithUtang.setText(Long.toString(details.customersWithUtang()));
        customersNote.setText("of " + details.totalCustomers() + (details.totalCustomers() == 1 ? " customer" : " customers"));
        expiringProducts.setText(Long.toString(summary.expiringProducts()));
        dashboardRange.setText("Expired + next " + DashboardDao.EXPIRING_DAYS + " days");

        fillList(expiringList, details.expiring().stream().map(item -> expiringRow(item, today)).toList(),
                "Nothing is expiring soon.");
        fillList(lowStockList, details.lowStock().stream().map(this::lowStockRow).toList(),
                "No products are low on stock.");
        fillList(balancesList, details.biggestBalances().stream().map(this::balanceRow).toList(),
                "No customer has unpaid utang.");
        fillList(activityList, details.recentActivity().stream().map(entry -> activityRow(entry, today)).toList(),
                "No utang or payments recorded yet.");
    }

    // ---------- Building the list rows ----------

    private Node expiringRow(DashboardDetails.ExpiringItem item, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, item.expirationDate());
        String when;
        String tone;
        if (days < 0) {
            when = "Expired " + (-days) + (days == -1 ? " day ago" : " days ago");
            tone = "pill-danger";
        } else if (days == 0) {
            when = "Expires today";
            tone = "pill-danger";
        } else {
            when = "In " + days + (days == 1 ? " day" : " days");
            tone = "pill-warning";
        }
        return row(grow(text(item.name())), pill(when, tone));
    }

    private Node lowStockRow(DashboardDetails.StockItem item) {
        Label amount = new Label(item.stock() == 0 ? "0 · out of stock" : item.stock() + " left");
        amount.getStyleClass().addAll("dash-amount", item.stock() == 0 ? "text-danger" : "text-warning");
        return row(grow(text(item.name())), amount);
    }

    private Node balanceRow(DashboardDetails.Balance balance) {
        Label amount = new Label(peso(balance.amount()));
        amount.getStyleClass().add("dash-amount");
        return row(avatar(balance.customerName()), grow(text(balance.customerName())), amount);
    }

    private Node activityRow(DashboardDetails.Activity entry, LocalDate today) {
        Label kind = pill(entry.utang() ? "UTANG" : "PAID", entry.utang() ? "pill-danger" : "pill");
        String description = entry.customerName();
        if (entry.utang() && entry.items() != null && !entry.items().isBlank()) {
            description += " — " + entry.items().strip();
        }
        Label amount = new Label((entry.utang() ? "+" : "−") + peso(entry.amount()));
        amount.getStyleClass().addAll("dash-amount", entry.utang() ? "text-danger" : "text-success");
        Label time = new Label(when(entry.time(), today));
        time.getStyleClass().add("dash-time");
        return row(kind, grow(text(description)), amount, time);
    }

    // ---------- Small helpers ----------

    private static void fillList(VBox list, List<Node> rows, String emptyMessage) {
        if (rows.isEmpty()) {
            Label empty = new Label(emptyMessage);
            empty.getStyleClass().add("dash-empty");
            list.getChildren().setAll(empty);
        } else {
            list.getChildren().setAll(rows);
        }
    }

    private static HBox row(Node... parts) {
        HBox row = new HBox(10, parts);
        // Only the growing text may shrink (ending with "…"); tags, amounts and times keep their full width.
        for (Node part : parts) {
            if (part instanceof Label label && !label.getStyleClass().contains("dash-text")) {
                label.setMinWidth(Label.USE_PREF_SIZE);
            }
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("dash-row");
        return row;
    }

    private static Label text(String value) {
        Label label = new Label(value);
        label.getStyleClass().add("dash-text");
        label.setMinWidth(0);
        return label;
    }

    /** Lets a label take the free space in its row (long names end with "…"). */
    private static Label grow(Label label) {
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        return label;
    }

    private static Label pill(String value, String tone) {
        Label label = new Label(value);
        label.getStyleClass().add("pill");
        if (!tone.equals("pill")) label.getStyleClass().add(tone);
        label.setMinWidth(Label.USE_PREF_SIZE);
        return label;
    }

    /** A small circle with the customer's initials, e.g. "Juan Reyes" → "JR". */
    private static Label avatar(String name) {
        StringBuilder initials = new StringBuilder();
        for (String part : name.strip().split("\\s+")) {
            if (!part.isEmpty() && initials.length() < 2) initials.append(Character.toUpperCase(part.charAt(0)));
        }
        Label label = new Label(initials.toString());
        label.getStyleClass().add("avatar");
        return label;
    }

    private static String peso(BigDecimal amount) {
        return "₱" + String.format("%,.2f", amount);
    }

    /** "1:20 PM" for today, "Yesterday", or "Dec 1" for older entries. */
    private static String when(LocalDateTime time, LocalDate today) {
        if (time == null) return "";
        LocalDate day = time.toLocalDate();
        if (day.equals(today)) return CLOCK.format(time);
        if (day.equals(today.minusDays(1))) return "Yesterday";
        return SHORT_DATE.format(time);
    }

    private void clearTotals() {
        totalProducts.setText("—");
        totalCredits.setText("—");
        expiringProducts.setText("—");
        customersWithUtang.setText("—");
        lowStockNote.setText(" ");
        customersNote.setText(" ");
        dashboardRange.setText("Expired + next " + DashboardDao.EXPIRING_DAYS + " days");
        for (VBox list : List.of(expiringList, lowStockList, balancesList, activityList)) {
            list.getChildren().clear();
        }
    }

    private void showStatus(String message, boolean error) {
        dashboardStatus.setText(message);
        dashboardStatus.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), error);
    }

    @FXML private void openExpiring() { navigate.accept(Destination.EXPIRING); }
    @FXML private void openInventory() { navigate.accept(Destination.INVENTORY); }
    @FXML private void openCredit() { navigate.accept(Destination.CREDIT); }
}
