package org.example.controller;

import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import org.apache.poi.ss.usermodel.Cell;
import org.example.model.Transaction;
import org.example.service.TransactionService;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public class MainController {
    private static final Pattern DATE_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    @FXML private TableView<Transaction> tableView;
    @FXML private TableColumn<Transaction, String> dateColumn;
    @FXML private TableColumn<Transaction, String> descColumn;
    @FXML private TableColumn<Transaction, Double> amountColumn;
    @FXML private TableColumn<Transaction, String> typeColumn;
    @FXML private TableColumn<Transaction, Void> actionsColumn;

    @FXML private TextField dateField;
    @FXML private Button fillDateButton;
    @FXML private TextField descField;
    @FXML private TextField amountField;
    @FXML private ComboBox<String> typeBox;
    @FXML private Button addButton;
    @FXML private Button exportButton;
    @FXML private Button clearButton;

    @FXML private Label balanceLabel;
    @FXML private Label totalBalanceLabel;

    @FXML private TabPane yearTabs;

    @FXML private TextField fromDateField;
    @FXML private TextField toDateField;
    @FXML private TextField descFilterField;
    @FXML private CheckBox incomeCheck;
    @FXML private CheckBox expenseCheck;
    @FXML private TextField minAmountField;
    @FXML private TextField maxAmountField;
    @FXML private Button applyFilterButton;
    @FXML private Button resetFilterButton;

    private final TransactionService service = new TransactionService();
    private ObservableList<Transaction> data;
    private Integer editingId = null;
    private Integer editingYear = null;

    @FXML
    public void initialize() {
        dateField.setText(LocalDate.now().toString());
        fillDateButton.setOnAction(e -> dateField.setText(LocalDate.now().toString()));

        typeBox.getItems().addAll("INCOME", "EXPENSE");
        typeBox.getSelectionModel().selectFirst();

        dateColumn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDate()));
        descColumn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDescription()));
        amountColumn.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getAmount()).asObject());
        typeColumn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getType()));

        amountColumn.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Double v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty ? null : String.format(java.util.Locale.getDefault(), "%.2f", v));
                setStyle("-fx-alignment: CENTER-RIGHT;");
            }
                    });
        balanceLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        totalBalanceLabel.setStyle("-fx-font-weight: bold;");

        setupActionsColumn();

        addButton.setOnAction(e -> submitForm());
        exportButton.setOnAction(e -> exportChooser());
        clearButton.setOnAction(e -> clearSelectedYear());

        applyFilterButton.setOnAction(e -> applyFilter());
        resetFilterButton.setOnAction(e -> resetFilter());

        setupYearTabsListener();
        refreshYearTabs();
        loadAll();
    }

    private void setupYearTabsListener() {
        yearTabs.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null) {
                resetFilterFieldsOnly();
                loadAll();
            }
        });
    }

    private void refreshYearTabs() {
        List<Integer> years = service.getYears();
        Integer keep = selectedYear();
        yearTabs.getTabs().clear();
        for (int y : years) {
            Tab tab = new Tab(String.valueOf(y));
            tab.setUserData(y);
            tab.setClosable(false);
            yearTabs.getTabs().add(tab);
        }
        if (!selectYearTab(keep) && !years.isEmpty()) selectYearTab(years.get(0));
    }

    private boolean selectYearTab(int year) {
        for (Tab t : yearTabs.getTabs()) {
            Integer y = (Integer) t.getUserData();
            if (y != null && y == year) { yearTabs.getSelectionModel().select(t); return true; }
        }
        return false;
    }

    private int selectedYear() {
        Tab t = yearTabs.getSelectionModel().getSelectedItem();
        if (t != null && t.getUserData() instanceof Integer y) return y;
        return LocalDate.now().getYear();
    }

    private void setupActionsColumn() {
        actionsColumn.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = new Button("Edit");
            private final Button delBtn  = new Button("Delete");
            private final HBox box = new HBox(6, editBtn, delBtn);
            {
                editBtn.setOnAction(e -> startEditRow(getTableView().getItems().get(getIndex())));
                delBtn.setOnAction(e -> deleteRow(getTableView().getItems().get(getIndex())));
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty); setGraphic(empty ? null : box);
            }
        });
    }

    private void startEditRow(Transaction t) {
        editingId = t.getId();
        editingYear = selectedYear();
        dateField.setText(t.getDate());
        descField.setText(t.getDescription());
        amountField.setText(String.valueOf(t.getAmount()));
        typeBox.setValue(t.getType());
        addButton.setText("Save");
    }

    private void submitForm() {
        if (editingId == null) addTransaction(); else saveEdit();
    }

    private void saveEdit() {
        String date = dateField.getText().trim();
        String desc = descField.getText().trim();
        String type = typeBox.getValue();
        String amtText = amountField.getText().trim();

        if (!DATE_PATTERN.matcher(date).matches()) { showAlert("Invalid date format", "Use YYYY-MM-DD"); return; }
        if (desc.isEmpty()) { showAlert("Description required", "Please enter a description."); return; }

        double amount;
        try { amount = Double.parseDouble(amtText); }
        catch (NumberFormatException ex) { showAlert("Invalid amount", "Enter a numeric value."); return; }

        int newYear;
        try { newYear = LocalDate.parse(date).getYear(); }
        catch (DateTimeParseException ex) { showAlert("Invalid date", "Date is not valid."); return; }

        Transaction updated = new Transaction(editingId, date, desc, amount, type);

        if (editingYear != null && newYear != editingYear) {
            service.delete(editingYear, editingId);
            service.add(newYear, new Transaction(0, date, desc, amount, type));
            if (!selectYearTab(newYear)) { refreshYearTabs(); selectYearTab(newYear); }
        } else {
            service.update(selectedYear(), updated);
        }

        resetForm();
        reloadPreservingFilter();
    }

    private void resetForm() {
        editingId = null; editingYear = null;
        addButton.setText("Add");
        descField.clear(); amountField.clear();
        dateField.setText(LocalDate.now().toString());
        if (!typeBox.getItems().isEmpty()) typeBox.getSelectionModel().selectFirst();
    }

    private void deleteRow(Transaction t) {
        Alert confirm = new Alert(AlertType.CONFIRMATION, "Delete this transaction?", ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText(null); confirm.setTitle("Confirm");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) { service.delete(selectedYear(), t.getId()); reloadPreservingFilter(); }
        });
    }

    private void addTransaction() {
        String date = dateField.getText().trim();
        String desc = descField.getText().trim();
        String type = typeBox.getValue();
        String amtText = amountField.getText().trim();

        if (!DATE_PATTERN.matcher(date).matches()) { showAlert("Invalid date format", "Use YYYY-MM-DD"); return; }
        if (desc.isEmpty()) { showAlert("Description required", "Please enter a description."); return; }

        double amount;
        try { amount = Double.parseDouble(amtText); }
        catch (NumberFormatException ex) { showAlert("Invalid amount", "Enter a numeric value."); return; }

        int y;
        try { y = LocalDate.parse(date).getYear(); }
        catch (DateTimeParseException ex) { showAlert("Invalid date", "Date is not valid."); return; }

        service.add(y, new Transaction(0, date, desc, amount, type));
        if (!selectYearTab(y)) { refreshYearTabs(); selectYearTab(y); }

        reloadPreservingFilter();
        amountField.clear(); descField.clear();
    }

    private void applyFilter() {
        String from = fromDateField.getText().trim();
        String to   = toDateField.getText().trim();
        String desc = descFilterField.getText().trim();

        if (!from.isBlank() && !DATE_PATTERN.matcher(from).matches()) { showAlert("Invalid 'From' date", "Use YYYY-MM-DD"); return; }
        if (!to.isBlank()   && !DATE_PATTERN.matcher(to).matches())   { showAlert("Invalid 'To' date", "Use YYYY-MM-DD"); return; }

        Double min = null, max = null;
        try { if (!minAmountField.getText().trim().isBlank()) min = Double.parseDouble(minAmountField.getText().trim()); }
        catch (NumberFormatException ex) { showAlert("Invalid min amount", "Enter a number."); return; }
        try { if (!maxAmountField.getText().trim().isBlank()) max = Double.parseDouble(maxAmountField.getText().trim()); }
        catch (NumberFormatException ex) { showAlert("Invalid max amount", "Enter a number."); return; }

        String type = null;
        boolean inc = incomeCheck.isSelected();
        boolean exp = expenseCheck.isSelected();
        if (inc ^ exp) type = inc ? "INCOME" : "EXPENSE";

        List<Transaction> list = service.getFiltered(selectedYear(), emptyToNull(from), emptyToNull(to), type,
                desc, min, max);
        data = FXCollections.observableArrayList(list);
        tableView.setItems(data);
        updateBalancesShownOnly();
    }

    private static String emptyToNull(String s) { return (s == null || s.isBlank()) ? null : s; }

    private void resetFilter() {
        resetFilterFieldsOnly();
        loadAll();
    }

    private void resetFilterFieldsOnly() {
        fromDateField.clear(); toDateField.clear();
        descFilterField.clear();
        incomeCheck.setSelected(false);
        expenseCheck.setSelected(false);
        minAmountField.clear(); maxAmountField.clear();
    }

    private void loadAll() {
        data = FXCollections.observableArrayList(service.getAll(selectedYear()));
        tableView.setItems(data);
        updateBalances();
    }

    private void reloadPreservingFilter() {
        if (isAnyFilterActive()) applyFilter(); else loadAll();
    }

    private boolean isAnyFilterActive() {
        return !(fromDateField.getText().isBlank() &&
                toDateField.getText().isBlank() &&
                descFilterField.getText().isBlank() &&
                !incomeCheck.isSelected() &&
                !expenseCheck.isSelected() &&
                minAmountField.getText().isBlank() &&
                maxAmountField.getText().isBlank());
    }

    private void exportChooser() {
        List<String> options = Arrays.asList(
                "CSV (trenutni prikaz)",
                "XLSX (trenutni prikaz)",
                "XLSX (vsa leta)"
        );
        ChoiceDialog<String> dlg = new ChoiceDialog<>(options.get(0), options);
        dlg.setTitle("Export"); dlg.setHeaderText(null);
        dlg.setContentText("Izberi tip izvoza:");
        dlg.showAndWait().ifPresent(choice -> {
            switch (choice) {
                case "CSV (trenutni prikaz)" -> exportCsv();
                case "XLSX (trenutni prikaz)" -> exportXlsx(false);
                case "XLSX (vsa leta)" -> exportXlsx(true);
            }
        });
    }

    private void exportCsv() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export CSV");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        fc.setInitialFileName("transactions-" + selectedYear() + "-" + LocalDate.now() + ".csv");
        File file = fc.showSaveDialog(tableView.getScene().getWindow());
        if (file == null) return;

        char delimiter = detectDelimiter();

        try (OutputStream os = new FileOutputStream(file);
             OutputStreamWriter osw = new OutputStreamWriter(os, StandardCharsets.UTF_8);
             BufferedWriter w = new BufferedWriter(osw)) {
            os.write(0xEF); os.write(0xBB); os.write(0xBF);
            for (Transaction t : data) {
                String line = String.join(String.valueOf(delimiter),
                        quote(t.getDate()),
                        quote(t.getDescription()),
                        quote(formatAmount(t.getAmount())),
                        quote(t.getType()));
                w.write(line); w.write("\r\n");
            }
        } catch (IOException e) {
            e.printStackTrace();
            showAlert("Export failed", e.getMessage());
        }
    }

    private void exportXlsx(boolean allYears) {
        FileChooser fc = new FileChooser();
        fc.setTitle(allYears ? "Export XLSX (vsa leta)" : "Export XLSX (trenutni prikaz)");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Workbook", "*.xlsx"));
        fc.setInitialFileName(allYears ? "transactions-all-" + LocalDate.now() + ".xlsx"
                : "transactions-" + selectedYear() + "-" + LocalDate.now() + ".xlsx");
        File file = fc.showSaveDialog(tableView.getScene().getWindow());
        if (file == null) return;

        try (Workbook wb = new XSSFWorkbook()) {
            CellStyle money = wb.createCellStyle();
            DataFormat df = wb.createDataFormat();
            money.setDataFormat(df.getFormat("#,##0.00"));

            if (allYears) {
                for (int y : service.getYears()) writeSheet(wb, y, service.getAll(y), money);
            } else {
                writeSheet(wb, selectedYear(), new ArrayList<>(data), money);
            }
            try (FileOutputStream out = new FileOutputStream(file)) { wb.write(out); }
        } catch (Exception e) {
            e.printStackTrace();
            showAlert("Export XLSX failed", e.getMessage());
        }
    }

    private void writeSheet(Workbook wb, int year, List<Transaction> rows, CellStyle moneyStyle) {
        Sheet sh = wb.createSheet(String.valueOf(year));
        int r = 0;
        Row h = sh.createRow(r++);
        h.createCell(0).setCellValue("Date");
        h.createCell(1).setCellValue("Description");
        h.createCell(2).setCellValue("Amount");
        h.createCell(3).setCellValue("Type");

        for (Transaction t : rows) {
            Row row = sh.createRow(r++);
            row.createCell(0).setCellValue(t.getDate());
            row.createCell(1).setCellValue(t.getDescription());
            Cell amt = row.createCell(2); amt.setCellValue(t.getAmount()); amt.setCellStyle(moneyStyle);
            row.createCell(3).setCellValue(t.getType());
        }
        for (int i = 0; i < 4; i++) sh.autoSizeColumn(i);
    }

    private char detectDelimiter() {
        char decSep = new DecimalFormatSymbols(java.util.Locale.getDefault()).getDecimalSeparator();
        return (decSep == ',') ? ';' : ',';
    }

    private String quote(String s) {
        if (s == null) s = "";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private String formatAmount(double amount) {
        String plain = BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString();
        char decSep = new DecimalFormatSymbols(java.util.Locale.getDefault()).getDecimalSeparator();
        if (decSep != '.') plain = plain.replace('.', decSep);
        return plain;
    }

    private void updateBalances() {
        updateBalancesShownOnly();
        totalBalanceLabel.setText(String.format("%.2f", service.getTotalBalance()));
    }

    private void updateBalancesShownOnly() {
        double sum = 0;
        for (Transaction t : data) sum += "INCOME".equals(t.getType()) ? t.getAmount() : -t.getAmount();
        balanceLabel.setText(String.format("%.2f", sum));
    }

    private void clearSelectedYear() {
        int y = selectedYear();
        service.clearYear(y);
        refreshYearTabs();
        if (!selectYearTab(y)) selectYearTab(LocalDate.now().getYear());
        loadAll();
    }

    private void showAlert(String title, String content) {
        Alert alert = new Alert(AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
