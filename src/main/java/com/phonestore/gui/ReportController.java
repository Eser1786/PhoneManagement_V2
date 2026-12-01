package com.phonestore.gui;

import com.phonestore.bus.ReportBUS;
import com.phonestore.dto.RevenuePointDTO;
import com.phonestore.dto.TopProductDTO;
import com.phonestore.exception.BusinessException;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Function;

public class ReportController implements Initializable {

    private static final int TOP_LIMIT = 10;
    private static final int PIE_LIMIT = 5;
    private static final int MAX_DAYS = 62;
    private static final String DB_ERROR =
            "Không kết nối được cơ sở dữ liệu. Hãy chạy \"docker compose up -d\" rồi bấm Áp dụng lại.";

    private static final NumberFormat MONEY = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"));
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static { MONEY.setMaximumFractionDigits(0); }

    @FXML private Label rangeLabel;
    @FXML private Label statusLabel;
    @FXML private DatePicker fromDate;
    @FXML private DatePicker toDate;
    @FXML private Button applyBtn;
    @FXML private Label totalRevenue;
    @FXML private Label totalProfit;
    @FXML private Label profitMargin;
    @FXML private Label totalOrders;

    @FXML private LineChart<String, Number> revenueChart;
    @FXML private BarChart<String, Number> profitChart;
    @FXML private PieChart brandChart;

    @FXML private TableView<TopRow> topTable;
    @FXML private TableColumn<TopRow, TopRow> colTopName;
    @FXML private TableColumn<TopRow, TopRow> colTopQty;
    @FXML private TableColumn<TopRow, TopRow> colTopRev;

    @FXML private TableView<DayStat> dailyTable;
    @FXML private TableColumn<DayStat, DayStat> colDayDate;
    @FXML private TableColumn<DayStat, DayStat> colDayOrders;
    @FXML private TableColumn<DayStat, DayStat> colDayRev;
    @FXML private TableColumn<DayStat, DayStat> colDayProfit;
    @FXML private TableColumn<DayStat, DayStat> colDayMargin;

    private ReportData currentData;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        toDate.setValue(LocalDate.now());
        fromDate.setValue(LocalDate.now().minusDays(6));
        setupTables();
        onApply();
    }

    @FXML
    private void onPreset7Days() {
        toDate.setValue(LocalDate.now());
        fromDate.setValue(LocalDate.now().minusDays(6));
        onApply();
    }

    @FXML
    private void onPresetThisMonth() {
        LocalDate now = LocalDate.now();
        fromDate.setValue(now.withDayOfMonth(1));
        toDate.setValue(now);
        onApply();
    }

    @FXML
    private void onPresetLastMonth() {
        LocalDate lastMonth = LocalDate.now().minusMonths(1);
        fromDate.setValue(lastMonth.withDayOfMonth(1));
        toDate.setValue(lastMonth.withDayOfMonth(lastMonth.lengthOfMonth()));
        onApply();
    }

    @FXML
    private void onApply() {
        LocalDate from = fromDate.getValue();
        LocalDate to = toDate.getValue();
        if (from == null || to == null) {
            showStatus("Vui lòng chọn đủ ngày bắt đầu và ngày kết thúc.", true);
            return;
        }
        if (from.isAfter(to)) {
            showStatus("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.", true);
            return;
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            showStatus("Chỉ xem tối đa " + MAX_DAYS + " ngày mỗi lần.", true);
            return;
        }

        applyBtn.setDisable(true);
        showStatus("Đang tải dữ liệu...", false);

        Task<ReportData> task = new Task<>() {
            @Override protected ReportData call() {
                return loadData(from, to);
            }
        };
        task.setOnSucceeded(e -> {
            applyBtn.setDisable(false);
            currentData = task.getValue();
            fill(currentData, from, to);
            showStatus("", false);
        });
        task.setOnFailed(e -> {
            applyBtn.setDisable(false);
            Throwable ex = task.getException();
            showStatus(ex instanceof BusinessException && ex.getMessage() != null ? ex.getMessage() : DB_ERROR, true);
        });
        Thread t = new Thread(task, "report-loader");
        t.setDaemon(true);
        t.start();
    }

    @FXML
    private void onExportCsv() {
        if (currentData == null || currentData.days().isEmpty()) {
            showStatus("Chưa có dữ liệu báo cáo để xuất.", true);
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Xuất báo cáo doanh thu");
        chooser.setInitialFileName("BaoCaoDoanhThu_" + LocalDate.now() + ".csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV (Excel) (*.csv)", "*.csv"));
        File file = chooser.showSaveDialog(applyBtn.getScene().getWindow());
        if (file == null) return;

        try (BufferedWriter writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            writer.write('\ufeff'); // BOM UTF-8 để Excel mở tiếng Việt không bị lỗi font
            writer.write("BAO CAO DOANH THU & LOI NHUAN (" + rangeLabel.getText() + ")\n\n");
            writer.write("Ngay,So don hang,Doanh thu (VND),Loi nhuan gop (VND),Ty suat loi nhuan (%)\n");
            for (DayStat d : currentData.days()) {
                writer.write(String.format("%s,%d,%s,%s,%s\n",
                        d.date().format(FULL),
                        d.orders(),
                        d.revenue().toPlainString(),
                        d.profit().toPlainString(),
                        calcMarginText(d.revenue(), d.profit())));
            }
            writer.write("\nTOP SAN PHAM BAN CHAY\n");
            writer.write("San pham,So luong ban,Doanh thu (VND)\n");
            for (TopRow t : currentData.topProducts()) {
                writer.write(String.format("\"%s\",%d,%s\n",
                        t.name().replace("\"", "\"\""),
                        t.quantity(),
                        t.revenue().toPlainString()));
            }
            Alert ok = new Alert(Alert.AlertType.INFORMATION, "Đã xuất báo cáo thành công tại:\n" + file.getAbsolutePath());
            ok.setTitle("Xuất báo cáo");
            ok.setHeaderText(null);
            ok.showAndWait();
        } catch (IOException ex) {
            showStatus("Lỗi xuất file CSV: " + ex.getMessage(), true);
        }
    }

    private void showStatus(String text, boolean error) {
        statusLabel.setText(text);
        statusLabel.getStyleClass().remove("rep-status-error");
        if (error) statusLabel.getStyleClass().add("rep-status-error");
    }

    private void fill(ReportData d, LocalDate from, LocalDate to) {
        rangeLabel.setText("Từ " + from.format(FULL) + " đến " + to.format(FULL));

        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal profit = BigDecimal.ZERO;
        int orders = 0;
        for (DayStat s : d.days()) {
            revenue = revenue.add(s.revenue());
            profit = profit.add(s.profit());
            orders += s.orders();
        }
        totalRevenue.setText(formatMoney(revenue));
        totalProfit.setText(formatMoney(profit));
        profitMargin.setText(calcMarginText(revenue, profit));
        totalOrders.setText(String.valueOf(orders));

        XYChart.Series<String, Number> rev = new XYChart.Series<>();
        XYChart.Series<String, Number> pro = new XYChart.Series<>();
        for (DayStat s : d.days()) {
            String label = s.date().format(DAY);
            rev.getData().add(new XYChart.Data<>(label, s.revenue().doubleValue() / 1_000_000.0));
            pro.getData().add(new XYChart.Data<>(label, s.profit().doubleValue() / 1_000_000.0));
        }
        revenueChart.getData().setAll(List.of(rev));
        profitChart.getData().setAll(List.of(pro));

        List<PieChart.Data> slices = new ArrayList<>();
        for (ProductShare p : d.shares()) {
            slices.add(new PieChart.Data(p.name(), p.revenue().doubleValue()));
        }
        brandChart.setData(FXCollections.observableArrayList(slices));

        topTable.getItems().setAll(d.topProducts());
        dailyTable.getItems().setAll(d.days());
    }

    private void setupTables() {
        topTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        topTable.setPlaceholder(new Label("Không có dữ liệu bán hàng trong khoảng thời gian này"));
        textColumn(colTopName, TopRow::name);
        textColumn(colTopQty, r -> String.valueOf(r.quantity()));
        textColumn(colTopRev, r -> formatMoney(r.revenue()));

        dailyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        dailyTable.setPlaceholder(new Label("Không có dữ liệu giao dịch trong khoảng thời gian này"));
        textColumn(colDayDate, r -> r.date().format(FULL));
        textColumn(colDayOrders, r -> String.valueOf(r.orders()));
        textColumn(colDayRev, r -> formatMoney(r.revenue()));
        textColumn(colDayProfit, r -> formatMoney(r.profit()));
        textColumn(colDayMargin, r -> calcMarginText(r.revenue(), r.profit()));
    }

    private static <T> void textColumn(TableColumn<T, T> col, Function<T, String> getter) {
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<T>(c.getValue()));
        col.setCellFactory(c -> new TableCell<T, T>() {
            @Override protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : getter.apply(item));
            }
        });
    }

    private static String calcMarginText(BigDecimal revenue, BigDecimal profit) {
        if (revenue == null || revenue.compareTo(BigDecimal.ZERO) <= 0 || profit == null) {
            return "0.0%";
        }
        BigDecimal pct = profit.multiply(new BigDecimal("100"))
                .divide(revenue, 1, RoundingMode.HALF_UP);
        return pct.toPlainString() + "%";
    }

    private static String formatMoney(BigDecimal amount) {
        return MONEY.format(amount == null ? BigDecimal.ZERO : amount) + " ₫";
    }

    public record DayStat(LocalDate date, BigDecimal revenue, BigDecimal profit, int orders) { }

    public record ProductShare(String name, BigDecimal revenue) { }

    public record TopRow(String name, int quantity, BigDecimal revenue) { }

    public record ReportData(List<DayStat> days, List<ProductShare> shares, List<TopRow> topProducts) { }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private ReportData loadData(LocalDate from, LocalDate to) {
        ReportBUS bus = new ReportBUS();

        List<DayStat> days = new ArrayList<>();
        List<RevenuePointDTO> points = bus.getRevenueByDay(from, to);
        for (int i = 0; i < points.size(); i++) {
            RevenuePointDTO p = points.get(i);
            days.add(new DayStat(dateOf(p.getPeriod(), from, i), nz(p.getRevenue()), nz(p.getProfit()), p.getOrderCount()));
        }

        List<TopRow> top = new ArrayList<>();
        List<ProductShare> shares = new ArrayList<>();
        for (TopProductDTO p : bus.getTopProducts(from, to, TOP_LIMIT)) {
            String name = label(p.getProductName(), p.getStorage(), p.getColor());
            top.add(new TopRow(name, p.getQuantitySold(), nz(p.getRevenue())));
            if (shares.size() < PIE_LIMIT) shares.add(new ProductShare(name, nz(p.getRevenue())));
        }

        return new ReportData(days, shares, top);
    }

    private static LocalDate dateOf(String period, LocalDate from, int index) {
        try {
            return LocalDate.parse(period);
        } catch (RuntimeException e) {
            return from.plusDays(index);
        }
    }

    private static String label(String name, String storage, String color) {
        StringBuilder sb = new StringBuilder(name == null ? "" : name);
        if (storage != null && !storage.isBlank()) sb.append(' ').append(storage);
        if (color != null && !color.isBlank()) sb.append(" - ").append(color);
        return sb.toString();
    }
}