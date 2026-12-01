package com.phonestore.gui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.phonestore.bus.InventoryBUS;
import com.phonestore.dao.InventoryDAO;
import com.phonestore.dto.InventoryDTO;
import com.phonestore.dto.ProductSpecDTO;
import com.phonestore.exception.BusinessException;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.print.PageLayout;
import javafx.print.PrinterJob;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

public class InventoryController {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter CODE_DATE_FMT =
            DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final String ALL_MONTHS = "Tất cả tháng";
    private static final String ALL_YEARS = "Tất cả năm";

    @FXML private TabPane tabPaneInventory;
    @FXML private Label lblLowStockAlert;
    @FXML private Label lblMovementInfo;

    // Tab 1: Tồn kho
    @FXML private TextField txtSearchStock;
    @FXML private ComboBox<String> cmbStockFilter;
    @FXML private Spinner<Integer> spnLowStockThreshold;
    @FXML private TableView<ProductSpecDTO> tblStock;
    @FXML private TableColumn<ProductSpecDTO, String> colSpecId;
    @FXML private TableColumn<ProductSpecDTO, String> colProductName;
    @FXML private TableColumn<ProductSpecDTO, String> colRam;
    @FXML private TableColumn<ProductSpecDTO, String> colStorage;
    @FXML private TableColumn<ProductSpecDTO, String> colColor;
    @FXML private TableColumn<ProductSpecDTO, Integer> colStockQty;
    @FXML private TableColumn<ProductSpecDTO, String> colStockStatus;

    // Tab 2: Nhập / Xuất kho
    @FXML private ComboBox<String> cmbMovementType;
    @FXML private ComboBox<ProductSpecDTO> cmbTargetSpec;
    @FXML private TextField txtQuantity;
    @FXML private TextField txtReferenceCode;
    @FXML private TextField txtNote;
    @FXML private Button btnSubmitMovement;

    // Tab 3: Lịch sử kho
    @FXML private TextField txtSearchHistory;
    @FXML private ComboBox<String> cmbHistoryTypeFilter;
    @FXML private ComboBox<String> cmbHistoryMonthFilter;
    @FXML private ComboBox<String> cmbHistoryYearFilter;
    @FXML private Label lblHistorySummary;
    @FXML private TableView<InventoryDTO> tblHistory;
    @FXML private TableColumn<InventoryDTO, String> colReceiptId;
    @FXML private TableColumn<InventoryDTO, String> colHistoryProductName;
    @FXML private TableColumn<InventoryDTO, String> colHistorySpec;
    @FXML private TableColumn<InventoryDTO, String> colHistoryType;
    @FXML private TableColumn<InventoryDTO, Integer> colHistoryQty;
    @FXML private TableColumn<InventoryDTO, String> colHistoryNote;
    @FXML private TableColumn<InventoryDTO, String> colCreatedDate;
    @FXML private TableColumn<InventoryDTO, Void> colHistoryAction;

    private final InventoryBUS inventoryBUS = new InventoryBUS();
    private final InventoryDAO inventoryDAO = new InventoryDAO();

    private final Map<Integer, String> productNameMap = new HashMap<>();
    private final Map<Integer, ProductSpecDTO> specMap = new HashMap<>();

    private final ObservableList<ProductSpecDTO> allStockItems = FXCollections.observableArrayList();
    private final ObservableList<ProductSpecDTO> filteredStockItems = FXCollections.observableArrayList();
    private final ObservableList<InventoryDTO> allHistoryItems = FXCollections.observableArrayList();
    private final ObservableList<InventoryDTO> filteredHistoryItems = FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        setupControls();
        setupStockTable();
        setupHistoryTable();
        loadAllData();
    }

    private void setupControls() {
        cmbStockFilter.setItems(FXCollections.observableArrayList(
                "Tất cả tồn kho",
                "Sắp hết hàng",
                "Hết hàng"
        ));
        cmbStockFilter.getSelectionModel().selectFirst();

        spnLowStockThreshold.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(
                        1, 1000, InventoryBUS.DEFAULT_LOW_STOCK_THRESHOLD
                )
        );

        cmbMovementType.setItems(FXCollections.observableArrayList(
                InventoryBUS.TYPE_IMPORT,
                InventoryBUS.TYPE_EXPORT
        ));
        cmbMovementType.getSelectionModel().selectFirst();
        cmbMovementType.valueProperty().addListener((obs, oldVal, newVal) -> updateMovementModeUI(newVal));
        updateMovementModeUI(cmbMovementType.getValue());

        cmbTargetSpec.setConverter(new StringConverter<>() {
            @Override
            public String toString(ProductSpecDTO spec) {
                if (spec == null) return "";
                String code = formatSpecCode(spec.getSpecId());
                String productName = getProductNameBySpec(spec);
                String detail = formatSpecDetail(spec);
                return "[" + code + "] " + productName
                        + (detail.isBlank() ? "" : " (" + detail + ")")
                        + " — Tồn: " + spec.getStockQuantity();
            }

            @Override
            public ProductSpecDTO fromString(String string) {
                return null;
            }
        });

        cmbHistoryTypeFilter.setItems(FXCollections.observableArrayList(
                "Tất cả",
                InventoryBUS.TYPE_IMPORT,
                InventoryBUS.TYPE_EXPORT
        ));
        cmbHistoryTypeFilter.getSelectionModel().selectFirst();

        List<String> months = new ArrayList<>();
        months.add(ALL_MONTHS);
        for (int m = 1; m <= 12; m++) {
            months.add("Tháng " + m);
        }
        cmbHistoryMonthFilter.setItems(FXCollections.observableArrayList(months));
        cmbHistoryMonthFilter.getSelectionModel().selectFirst();

        cmbHistoryYearFilter.setItems(FXCollections.observableArrayList(ALL_YEARS, String.valueOf(LocalDate.now().getYear())));
        cmbHistoryYearFilter.getSelectionModel().selectFirst();

        txtSearchStock.textProperty().addListener((obs, o, n) -> applyStockFilter());
        cmbStockFilter.valueProperty().addListener((obs, o, n) -> applyStockFilter());
        spnLowStockThreshold.valueProperty().addListener((obs, o, n) -> {
            updateLowStockBadge();
            applyStockFilter();
            tblStock.refresh();
        });

        txtSearchHistory.textProperty().addListener((obs, o, n) -> applyHistoryFilter());
        cmbHistoryTypeFilter.valueProperty().addListener((obs, o, n) -> applyHistoryFilter());
        cmbHistoryMonthFilter.valueProperty().addListener((obs, o, n) -> applyHistoryFilter());
        cmbHistoryYearFilter.valueProperty().addListener((obs, o, n) -> applyHistoryFilter());
    }

    private void updateMovementModeUI(String mode) {
        String datePart = LocalDate.now().format(CODE_DATE_FMT);
        int nextSeq = allHistoryItems.size() + 1;
        if (InventoryBUS.TYPE_EXPORT.equals(mode)) {
            btnSubmitMovement.setText("Xác nhận phiếu xuất kho");
            lblMovementInfo.setText("Xuất kho sẽ trừ tồn kho của phiên bản máy đã chọn và lưu phiếu xuất.");
            txtReferenceCode.setText(String.format("PX-%s-%03d", datePart, nextSeq));
        } else {
            btnSubmitMovement.setText("Xác nhận phiếu nhập kho");
            lblMovementInfo.setText("Nhập kho sẽ cộng tồn kho của phiên bản máy đã chọn và lưu phiếu nhập.");
            txtReferenceCode.setText(String.format("PN-%s-%03d", datePart, nextSeq));
        }
    }

    private void setupStockTable() {
        colSpecId.setCellValueFactory(c ->
                new SimpleStringProperty(formatSpecCode(c.getValue().getSpecId())));
        colProductName.setCellValueFactory(c ->
                new SimpleStringProperty(getProductNameBySpec(c.getValue())));
        colRam.setCellValueFactory(c ->
                new SimpleStringProperty(safeStr(c.getValue().getRam())));
        colStorage.setCellValueFactory(c ->
                new SimpleStringProperty(safeStr(c.getValue().getStorage())));
        colColor.setCellValueFactory(c ->
                new SimpleStringProperty(safeStr(c.getValue().getColor())));
        colStockQty.setCellValueFactory(c ->
                new SimpleIntegerProperty(c.getValue().getStockQuantity()).asObject());

        colStockStatus.setCellValueFactory(c -> {
            int qty = c.getValue().getStockQuantity();
            int threshold = getThreshold();
            String statusText;
            if (qty <= 0) {
                statusText = "Hết hàng";
            } else if (qty <= threshold) {
                statusText = "Sắp hết hàng";
            } else {
                statusText = "Còn hàng";
            }
            return new SimpleStringProperty(statusText);
        });

        colStockStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null ? null : badge(item, stockBadgeClass(item)));
            }
        });

        tblStock.setItems(filteredStockItems);
    }

    private void setupHistoryTable() {
        colReceiptId.setCellValueFactory(c -> {
            InventoryDTO log = c.getValue();
            return new SimpleStringProperty(formatReceiptCode(log));
        });

        colHistoryProductName.setCellValueFactory(c -> {
            Integer specId = c.getValue().getSpecId();
            if (specId == null) return new SimpleStringProperty("—");
            ProductSpecDTO spec = specMap.get(specId);
            return new SimpleStringProperty(spec != null ? getProductNameBySpec(spec) : "Phiên bản #" + specId);
        });

        colHistorySpec.setCellValueFactory(c -> {
            Integer specId = c.getValue().getSpecId();
            if (specId == null) return new SimpleStringProperty("—");
            ProductSpecDTO spec = specMap.get(specId);
            String code = formatSpecCode(specId);
            return new SimpleStringProperty(spec != null
                    ? code + " (" + formatSpecDetail(spec) + ")"
                    : code);
        });

        colHistoryType.setCellValueFactory(c -> {
            String rawType = safeStr(c.getValue().getTransactionType());
            if (rawType.isBlank()) {
                rawType = isExportLog(c.getValue()) ? "Xuất kho" : "Nhập kho";
            }
            return new SimpleStringProperty(rawType);
        });

        colHistoryType.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null || item.isBlank()
                        ? null : badge(item, historyBadgeClass(item)));
            }
        });

        colHistoryQty.setCellValueFactory(c -> {
            InventoryDTO log = c.getValue();
            int qty = log.getQuantityIn() > 0 ? log.getQuantityIn() : log.getQuantityOut();
            return new SimpleIntegerProperty(qty).asObject();
        });

        colHistoryQty.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setStyle("");
                } else {
                    InventoryDTO log = getTableRow().getItem();
                    boolean isOut = isExportLog(log);
                    setText((isOut ? "-" : "+") + item);
                    setStyle(isOut
                            ? "-fx-text-fill: #dc2626; -fx-font-weight: bold;"
                            : "-fx-text-fill: #16a34a; -fx-font-weight: bold;");
                }
            }
        });

        colHistoryNote.setCellValueFactory(c ->
                new SimpleStringProperty(safeStr(c.getValue().getNotes())));

        colCreatedDate.setCellValueFactory(c -> {
            if (c.getValue().getTransactionDate() == null) {
                return new SimpleStringProperty("");
            }
            return new SimpleStringProperty(c.getValue().getTransactionDate().format(DATE_FMT));
        });

        // Cột In / Lưu trữ phiếu kho
        colHistoryAction.setCellFactory(col -> new TableCell<>() {
            private final Button btnPrint = new Button("In phiếu");
            {
                btnPrint.getStyleClass().add("inv-outline-btn");
                btnPrint.setOnAction(e -> {
                    InventoryDTO row = getTableView().getItems().get(getIndex());
                    showReceiptDialog(row);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnPrint);
                setAlignment(Pos.CENTER);
            }
        });

        tblHistory.setItems(filteredHistoryItems);
    }

    @FXML
    private void handleRefresh() {
        loadAllData();
    }

    private void loadAllData() {
        loadProductNames();
        loadStockData();
        loadHistoryData();
        updateMovementModeUI(cmbMovementType.getValue());
    }

    private void loadProductNames() {
        productNameMap.clear();
        productNameMap.putAll(inventoryDAO.getAllProductNames());
    }

    private void loadStockData() {
        try {
            List<ProductSpecDTO> rows = inventoryBUS.getLowStockSpecs(Integer.MAX_VALUE);
            allStockItems.setAll(rows);

            specMap.clear();
            for (ProductSpecDTO spec : rows) {
                specMap.put(spec.getSpecId(), spec);
            }

            ProductSpecDTO selectedSpec = cmbTargetSpec.getValue();
            cmbTargetSpec.setItems(FXCollections.observableArrayList(rows));
            if (selectedSpec != null) {
                ProductSpecDTO matched = specMap.get(selectedSpec.getSpecId());
                if (matched != null) {
                    cmbTargetSpec.getSelectionModel().select(matched);
                } else if (!rows.isEmpty()) {
                    cmbTargetSpec.getSelectionModel().selectFirst();
                }
            } else if (!rows.isEmpty()) {
                cmbTargetSpec.getSelectionModel().selectFirst();
            }

            updateLowStockBadge();
            applyStockFilter();
        } catch (BusinessException ex) {
            showError("Thông báo tồn kho", ex.getMessage());
        } catch (Exception ex) {
            showError("Lỗi tải dữ liệu tồn kho", ex.getMessage());
        }
    }

    private void loadHistoryData() {
        try {
            List<InventoryDTO> logs = inventoryBUS.getAllInventoryLogs();
            allHistoryItems.setAll(logs);
            rebuildYearOptions(logs);
            applyHistoryFilter();
        } catch (BusinessException ex) {
            showError("Thông báo lịch sử kho", ex.getMessage());
        } catch (Exception ex) {
            showError("Lỗi tải lịch sử kho", ex.getMessage());
        }
    }

    private void rebuildYearOptions(List<InventoryDTO> logs) {
        String keep = cmbHistoryYearFilter.getValue();
        Set<String> years = new TreeSet<>();
        years.add(String.valueOf(LocalDate.now().getYear()));
        for (InventoryDTO log : logs) {
            if (log.getTransactionDate() != null) {
                years.add(String.valueOf(log.getTransactionDate().getYear()));
            }
        }
        List<String> items = new ArrayList<>();
        items.add(ALL_YEARS);
        items.addAll(years);
        cmbHistoryYearFilter.setItems(FXCollections.observableArrayList(items));
        cmbHistoryYearFilter.setValue(keep != null && items.contains(keep) ? keep : ALL_YEARS);
    }

    private void updateLowStockBadge() {
        int threshold = getThreshold();
        long lowCount = allStockItems.stream()
                .filter(spec -> spec.getStockQuantity() <= threshold)
                .count();
        lblLowStockAlert.setText("Cảnh báo tồn thấp (≤ " + threshold + "): " + lowCount);
    }

    @FXML
    private void handleFilterStock() {
        applyStockFilter();
    }

    @FXML
    private void handleResetStockFilter() {
        txtSearchStock.clear();
        cmbStockFilter.getSelectionModel().selectFirst();
        applyStockFilter();
    }

    private void applyStockFilter() {
        String keyword = txtSearchStock.getText() == null
                ? ""
                : txtSearchStock.getText().trim().toLowerCase(Locale.ROOT);
        String filterMode = cmbStockFilter.getValue();
        int threshold = getThreshold();

        List<ProductSpecDTO> result = new ArrayList<>();
        for (ProductSpecDTO spec : allStockItems) {
            int qty = spec.getStockQuantity();
            if ("Sắp hết hàng".equals(filterMode) && (qty <= 0 || qty > threshold)) continue;
            if ("Hết hàng".equals(filterMode) && qty > 0) continue;

            if (!keyword.isEmpty()) {
                String haystack = (
                        formatSpecCode(spec.getSpecId()) + " " +
                        spec.getSpecId() + " " +
                        getProductNameBySpec(spec) + " " +
                        safeStr(spec.getRam()) + " " +
                        safeStr(spec.getStorage()) + " " +
                        safeStr(spec.getColor())
                ).toLowerCase(Locale.ROOT);
                if (!haystack.contains(keyword)) continue;
            }
            result.add(spec);
        }
        filteredStockItems.setAll(result);
    }

    private Label badge(String text, String colorClass) {
        Label b = new Label(text);
        b.getStyleClass().addAll("inv-badge", colorClass);
        return b;
    }

    private String stockBadgeClass(String status) {
        String s = normalize(status);
        if (s.contains("het hang")) return "inv-badge-red";
        if (s.contains("sap het")) return "inv-badge-yellow";
        return "inv-badge-green";
    }

    private String historyBadgeClass(String type) {
        String s = normalize(type);
        if (s.contains("nhap")) return "inv-badge-green";
        if (s.contains("xuat") || s.contains("ban")) return "inv-badge-blue";
        return "inv-badge-yellow";
    }

    private static String normalize(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').trim();
    }

    @FXML
    private void handleSubmitMovement() {
        ProductSpecDTO selectedSpec = cmbTargetSpec.getValue();
        if (selectedSpec == null) {
            showError("Thiếu thông tin", "Vui lòng chọn sản phẩm / cấu hình.");
            return;
        }

        int qty;
        try {
            qty = Integer.parseInt(txtQuantity.getText().trim());
        } catch (NumberFormatException e) {
            showError("Số lượng không hợp lệ", "Vui lòng nhập số nguyên hợp lệ.");
            return;
        }

        String mode = cmbMovementType.getValue();
        String refCode = txtReferenceCode.getText() == null ? "" : txtReferenceCode.getText().trim();
        String note = txtNote.getText() == null ? "" : txtNote.getText().trim();
        String fullNote = refCode.isBlank() ? note : ("[" + refCode + "] " + note).trim();

        try {
            if (InventoryBUS.TYPE_EXPORT.equals(mode)) {
                inventoryBUS.exportStock(selectedSpec.getSpecId(), qty, fullNote);
                showInfo("Thành công", "Đã lập phiếu xuất kho thành công.");
            } else {
                inventoryBUS.importStock(selectedSpec.getSpecId(), qty, fullNote);
                showInfo("Thành công", "Đã lập phiếu nhập kho thành công.");
            }
            handleClearMovementForm();
            loadAllData();
        } catch (BusinessException ex) {
            showError("Không thể thực hiện phiếu kho", ex.getMessage());
        } catch (Exception ex) {
            showError("Lỗi hệ thống", ex.getMessage());
        }
    }

    @FXML
    private void handleClearMovementForm() {
        txtQuantity.clear();
        txtNote.clear();
        updateMovementModeUI(cmbMovementType.getValue());
    }

    @FXML
    private void handleFilterHistory() {
        applyHistoryFilter();
    }

    @FXML
    private void handleResetHistoryFilter() {
        txtSearchHistory.clear();
        cmbHistoryTypeFilter.getSelectionModel().selectFirst();
        cmbHistoryMonthFilter.setValue(ALL_MONTHS);
        cmbHistoryYearFilter.setValue(ALL_YEARS);
        applyHistoryFilter();
    }

    private void applyHistoryFilter() {
        String keyword = txtSearchHistory.getText() == null
                ? ""
                : txtSearchHistory.getText().trim().toLowerCase(Locale.ROOT);
        String typeFilter = cmbHistoryTypeFilter.getValue();
        String monthFilter = cmbHistoryMonthFilter.getValue();
        String yearFilter = cmbHistoryYearFilter.getValue();

        int targetMonth = 0;
        if (monthFilter != null && monthFilter.startsWith("Tháng ")) {
            try {
                targetMonth = Integer.parseInt(monthFilter.replace("Tháng ", "").trim());
            } catch (NumberFormatException ignored) {
            }
        }
        int targetYear = 0;
        if (yearFilter != null && !ALL_YEARS.equals(yearFilter)) {
            try {
                targetYear = Integer.parseInt(yearFilter.trim());
            } catch (NumberFormatException ignored) {
            }
        }

        int totalIn = 0;
        int totalOut = 0;
        List<InventoryDTO> result = new ArrayList<>();

        for (InventoryDTO log : allHistoryItems) {
            String rowType = safeStr(log.getTransactionType());
            if (typeFilter != null && !"Tất cả".equals(typeFilter) && !typeFilter.equalsIgnoreCase(rowType)) {
                continue;
            }

            if (targetMonth > 0) {
                if (log.getTransactionDate() == null || log.getTransactionDate().getMonthValue() != targetMonth) {
                    continue;
                }
            }
            if (targetYear > 0) {
                if (log.getTransactionDate() == null || log.getTransactionDate().getYear() != targetYear) {
                    continue;
                }
            }

            if (!keyword.isEmpty()) {
                Integer specId = log.getSpecId();
                ProductSpecDTO spec = specId != null ? specMap.get(specId) : null;
                String prodName = spec != null ? getProductNameBySpec(spec) : "";
                String formattedReceipt = formatReceiptCode(log).toLowerCase(Locale.ROOT);
                String haystack = (
                        formattedReceipt + " " +
                        "gd#" + log.getInventoryId() + " " +
                        log.getInventoryId() + " " +
                        prodName + " " +
                        safeStr(log.getNotes())
                ).toLowerCase(Locale.ROOT);
                if (!haystack.contains(keyword)) continue;
            }

            totalIn += log.getQuantityIn();
            totalOut += log.getQuantityOut();
            result.add(log);
        }

        filteredHistoryItems.setAll(result);
        if (lblHistorySummary != null) {
            lblHistorySummary.setText(String.format("Số phiếu: %d | Tổng nhập: +%d | Tổng xuất: -%d",
                    result.size(), totalIn, totalOut));
        }
    }

    // =====================================================
    // XEM TRƯỚC, LƯU FILE (.TXT) & IN PHIẾU NHẬP / XUẤT KHO
    // =====================================================

    private void showReceiptDialog(InventoryDTO log) {
        String receiptCode = formatReceiptCode(log);
        Dialog<Void> dlg = new Dialog<>();
        dlg.setTitle("Chứng từ kho - " + receiptCode);
        dlg.setHeaderText(null);
        if (tblHistory.getScene() != null) dlg.initOwner(tblHistory.getScene().getWindow());

        DialogPane pane = dlg.getDialogPane();
        pane.getButtonTypes().add(ButtonType.CLOSE);

        TextArea area = new TextArea(buildReceiptText(log));
        area.setEditable(false);
        area.setFont(Font.font("Monospaced", 13));
        area.setPrefSize(520, 340);

        Button btnCopy = new Button("Sao chép");
        btnCopy.getStyleClass().add("inv-outline-btn");
        btnCopy.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(area.getText());
            Clipboard.getSystemClipboard().setContent(cc);
        });

        Button btnSave = new Button("Xuất Excel (.csv)");
        btnSave.getStyleClass().add("inv-outline-btn");
        btnSave.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Lưu phiếu kho ra Excel (CSV)");
            fc.setInitialFileName("PhieuKho_" + receiptCode + ".csv");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel CSV (*.csv)", "*.csv"));
            File file = fc.showSaveDialog(area.getScene().getWindow());
            if (file == null) return;

            Integer specId = log.getSpecId();
            ProductSpecDTO spec = specId != null ? specMap.get(specId) : null;
            String prodName = spec != null ? getProductNameBySpec(spec) : ("Sản phẩm #" + specId);
            String specDesc = spec != null ? (formatSpecCode(specId) + " - " + formatSpecDetail(spec)) : ("#" + specId);
            int qty = log.getQuantityIn() > 0 ? log.getQuantityIn() : log.getQuantityOut();
            String dateStr = log.getTransactionDate() != null ? log.getTransactionDate().format(DATE_FMT) : "";

            StringBuilder csv = new StringBuilder("\uFEFF");
            csv.append("Ma phieu,Loai giao dich,Ngay lap,Ten san pham,Cau hinh,So luong,Ghi chu\n");
            csv.append(String.format("\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",%d,\"%s\"\n",
                    receiptCode,
                    safeStr(log.getTransactionType()),
                    dateStr,
                    prodName.replace("\"", "\"\""),
                    specDesc.replace("\"", "\"\""),
                    qty,
                    safeStr(log.getNotes()).replace("\"", "\"\"")));

            try {
                Files.writeString(file.toPath(), csv.toString(), StandardCharsets.UTF_8);
                showInfo("Xuất Excel thành công", "Đã lưu phiếu kho tại:\n" + file.getAbsolutePath());
            } catch (IOException ex) {
                showError("Lỗi lưu file", ex.getMessage());
            }
        });

        Button btnPrint = new Button("In phiếu kho");
        btnPrint.getStyleClass().add("inv-primary-btn");
        btnPrint.setOnAction(e -> {
            PrinterJob job = PrinterJob.createPrinterJob();
            if (job == null) {
                showError("Lỗi máy in", "Không tìm thấy máy in nào trên hệ thống.");
                return;
            }
            if (!job.showPrintDialog(area.getScene().getWindow())) {
                job.cancelJob();
                return;
            }
            PageLayout layout = job.getJobSettings().getPageLayout();
            Text node = new Text(area.getText());
            node.setFont(Font.font("Monospaced", 11));
            node.setWrappingWidth(layout.getPrintableWidth());
            if (job.printPage(layout, node)) {
                job.endJob();
            } else {
                job.cancelJob();
            }
        });

        HBox actions = new HBox(10, btnCopy, btnSave, btnPrint);
        pane.setContent(new VBox(10, area, actions));
        dlg.showAndWait();
    }

    private String buildReceiptText(InventoryDTO log) {
        boolean isOut = isExportLog(log);
        String title = isOut ? "PHIẾU XUẤT KHO HÀNG HÓA" : "PHIẾU NHẬP KHO HÀNG HÓA";
        String code = formatReceiptCode(log);
        Integer specId = log.getSpecId();
        ProductSpecDTO spec = specId != null ? specMap.get(specId) : null;
        String prodName = spec != null ? getProductNameBySpec(spec) : ("Sản phẩm #" + specId);
        String specDesc = spec != null ? (formatSpecCode(specId) + " - " + formatSpecDetail(spec)) : ("#" + specId);
        int qty = log.getQuantityIn() > 0 ? log.getQuantityIn() : log.getQuantityOut();

        StringBuilder sb = new StringBuilder();
        sb.append("==================================================\n");
        sb.append("          CỬA HÀNG ĐIỆN THOẠI PHONESTORE          \n");
        sb.append("              ").append(title).append("\n");
        sb.append("==================================================\n");
        sb.append("Mã phiếu     : ").append(code).append('\n');
        sb.append("Loại giao dịch: ").append(safeStr(log.getTransactionType())).append('\n');
        sb.append("Ngày lập phiếu: ").append(log.getTransactionDate() != null ? log.getTransactionDate().format(DATE_FMT) : "").append('\n');
        sb.append("--------------------------------------------------\n");
        sb.append("Sản phẩm     : ").append(prodName).append('\n');
        sb.append("Cấu hình     : ").append(specDesc).append('\n');
        sb.append("Số lượng     : ").append(qty).append(" chiếc\n");
        sb.append("Ghi chú / NCC: ").append(safeStr(log.getNotes())).append('\n');
        sb.append("--------------------------------------------------\n");
        sb.append("   Người lập phiếu              Thủ kho xác nhận  \n");
        sb.append("   (Ký, ghi rõ họ tên)          (Ký, ghi rõ họ tên)\n");
        return sb.toString();
    }

    private String formatReceiptCode(InventoryDTO log) {
        String prefix = isExportLog(log) ? "PX-" : "PN-";
        return String.format("%s%04d", prefix, log.getInventoryId());
    }

    private boolean isExportLog(InventoryDTO log) {
        if (log == null) return false;
        String t = normalize(log.getTransactionType());
        return t.contains("xuat") || t.contains("ban") || log.getQuantityOut() > 0;
    }

    private String formatSpecCode(int specId) {
        return String.format("CFG-%03d", specId);
    }

    private String getProductNameBySpec(ProductSpecDTO spec) {
        if (spec == null) return "";
        Integer pid = spec.getProductId();
        if (pid != null && productNameMap.containsKey(pid)) {
            return productNameMap.get(pid);
        }
        return pid != null ? "Sản phẩm #" + pid : "Phiên bản #" + spec.getSpecId();
    }

    private String formatSpecDetail(ProductSpecDTO spec) {
        List<String> parts = new ArrayList<>();
        if (spec.getRam() != null && !spec.getRam().isBlank()) parts.add(spec.getRam().trim());
        if (spec.getStorage() != null && !spec.getStorage().isBlank()) parts.add(spec.getStorage().trim());
        if (spec.getColor() != null && !spec.getColor().isBlank()) parts.add(spec.getColor().trim());
        return String.join(" / ", parts);
    }

    private int getThreshold() {
        Integer v = spnLowStockThreshold.getValue();
        return v == null || v < 0 ? InventoryBUS.DEFAULT_LOW_STOCK_THRESHOLD : v;
    }

    private String safeStr(String s) {
        return s == null ? "" : s;
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message == null || message.isBlank() ? "Đã xảy ra lỗi không xác định." : message);
        alert.showAndWait();
    }

    private void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}