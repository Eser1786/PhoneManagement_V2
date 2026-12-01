package com.phonestore.gui;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.phonestore.bus.CategoryBUS;
import com.phonestore.bus.CustomerBUS;
import com.phonestore.bus.OrderBUS;
import com.phonestore.bus.ProductBUS;
import com.phonestore.dto.CategoryDTO;
import com.phonestore.dto.CustomerDTO;
import com.phonestore.dto.OrderDetailDTO;
import com.phonestore.dto.ProductListItemDTO;
import com.phonestore.dto.UserDTO;
import com.phonestore.exception.BusinessException;
import com.phonestore.util.AlertUtil;
import com.phonestore.util.FormatUtil;
import com.phonestore.util.SessionManager;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

public class SalesController {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final String SPEC_STATUS_ON_SALE = "Đang bán";

    @FXML private StackPane rootView;
    @FXML private TextField txtSearchProduct;
    @FXML private ComboBox<CategoryDTO> cbCategoryFilter;
    @FXML private TableView<ProductListItemDTO> tblCatalog;
    @FXML private TableColumn<ProductListItemDTO, ProductListItemDTO> colCatImage;
    @FXML private TableColumn<ProductListItemDTO, ProductListItemDTO> colCatName;
    @FXML private TableColumn<ProductListItemDTO, String> colCatPrice;
    @FXML private TableColumn<ProductListItemDTO, Integer> colCatStock;
    @FXML private TableColumn<ProductListItemDTO, Void> colCatAction;

    @FXML private TableView<CartItem> tblCart;
    @FXML private TableColumn<CartItem, String> colCartName;
    @FXML private TableColumn<CartItem, CartItem> colCartQty;
    @FXML private TableColumn<CartItem, String> colCartPrice;
    @FXML private TableColumn<CartItem, Void> colCartAction;

    @FXML private ComboBox<CustomerDTO> cbCustomer;
    @FXML private Label lblCustomerTierInfo;
    @FXML private ComboBox<String> cbPaymentMethod;
    @FXML private TextField txtDiscountPercent;
    @FXML private TextField txtOrderNote;
    @FXML private Label lblGrossTotal;
    @FXML private Label lblSubTotal;
    @FXML private TextField txtCashPaid;
    @FXML private Label lblChangeReturn;

    private final ProductBUS productBUS = new ProductBUS();
    private final CategoryBUS categoryBUS = new CategoryBUS();
    private final CustomerBUS customerBUS = new CustomerBUS();
    private final OrderBUS orderBUS = new OrderBUS();

    private final ObservableList<ProductListItemDTO> catalogData = FXCollections.observableArrayList();
    private final ObservableList<CartItem> cartData = FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        initCatalogColumns();
        initCartColumns();
        setupPaymentAndDiscountControls();
        loadCategories();
        loadCustomers();
        loadCatalogData();

        txtSearchProduct.textProperty().addListener((obs, o, n) -> loadCatalogData());
        cbCategoryFilter.setOnAction(e -> loadCatalogData());
        cbCustomer.valueProperty().addListener((obs, oldCus, newCus) -> applyAutoDiscountByCustomer(newCus));
        txtCashPaid.textProperty().addListener((obs, o, n) -> calculateChange());
        cbPaymentMethod.setOnAction(e -> calculateChange());
    }

    private void setupPaymentAndDiscountControls() {
        if (cbPaymentMethod != null) {
            cbPaymentMethod.setItems(FXCollections.observableArrayList(OrderBUS.PAYMENT_METHODS));
            if (!OrderBUS.PAYMENT_METHODS.isEmpty()) {
                cbPaymentMethod.getSelectionModel().selectFirst();
            }
        }
        applyAutoDiscountByCustomer(null);
    }

    private void applyAutoDiscountByCustomer(CustomerDTO customer) {
        BigDecimal discount = BigDecimal.ZERO;
        if (customer == null) {
            if (lblCustomerTierInfo != null) {
                lblCustomerTierInfo.setText("Khách vãng lai (0%)");
            }
        } else {
            String level = safeStr(customer.getMembershipLevel());
            if (level.isBlank()) level = "Bronze";
            discount = CustomerBUS.getDiscountPercentByLevel(level);
            if (lblCustomerTierInfo != null) {
                lblCustomerTierInfo.setText("Hạng " + level + " — Giảm " + discount.stripTrailingZeros().toPlainString() + "%");
            }
        }
        if (txtDiscountPercent != null) {
            txtDiscountPercent.setText(discount.stripTrailingZeros().toPlainString());
        }
        updateCartTotal();
    }

    private void initCatalogColumns() {
        // Cột hình ảnh sản phẩm
        colCatImage.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colCatImage.setCellFactory(col -> new TableCell<>() {
            private final ImageView imageView = new ImageView();
            {
                imageView.setFitWidth(46);
                imageView.setFitHeight(46);
                imageView.setPreserveRatio(true);
            }

            @Override
            protected void updateItem(ProductListItemDTO item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    Image img = resolveProductImage(item.getImageUrl());
                    if (img != null) {
                        imageView.setImage(img);
                        setGraphic(imageView);
                    } else {
                        Label placeholder = new Label("📱");
                        placeholder.setStyle("-fx-font-size: 22px;");
                        setGraphic(placeholder);
                    }
                    setAlignment(Pos.CENTER);
                }
            }
        });

        // Cột Tên + Màu sắc + Cấu hình đầy đủ
        colCatName.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colCatName.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(ProductListItemDTO item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    String title = item.getProductName() + " (" + safeStr(item.getRam()) + "/" + safeStr(item.getStorage())
                            + (safeStr(item.getColor()).isBlank() ? "" : " - " + item.getColor()) + ")";
                    Label lblTitle = new Label(title);
                    lblTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");

                    String sub = String.format("%s | %s | Pin %s | Cam %s",
                            safeStr(item.getProcessor()),
                            safeStr(item.getScreenSize()),
                            safeStr(item.getBattery()),
                            safeStr(item.getCameraMain()));
                    Label lblSub = new Label(sub);
                    lblSub.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");

                    VBox box = new VBox(2, lblTitle, lblSub);
                    box.setPadding(new Insets(3, 0, 3, 0));
                    setGraphic(box);
                }
            }
        });

        colCatPrice.setCellValueFactory(cellData ->
                new ReadOnlyObjectWrapper<>(FormatUtil.formatCurrency(cellData.getValue().getPrice())));
        colCatPrice.setStyle("-fx-alignment: CENTER-RIGHT;");

        colCatStock.setCellValueFactory(cellData ->
                new ReadOnlyObjectWrapper<>(cellData.getValue().getStockQuantity()));
        colCatStock.setStyle("-fx-alignment: CENTER;");

        colCatAction.setCellFactory(col -> new TableCell<>() {
            private final Button btnAdd = new Button("+ Chọn");
            {
                btnAdd.getStyleClass().add("app-btn-action");
                btnAdd.setOnAction(e -> {
                    ProductListItemDTO row = getTableView().getItems().get(getIndex());
                    addToCart(row);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    ProductListItemDTO row = getTableView().getItems().get(getIndex());
                    boolean canSell = isSellable(row);
                    btnAdd.setDisable(!canSell);
                    btnAdd.setText(canSell ? "+ Chọn" : "Hết hàng");
                    setGraphic(btnAdd);
                    setAlignment(Pos.CENTER);
                }
            }
        });
    }

    private Image resolveProductImage(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) return null;
        try {
            String cleanPath = imageUrl.startsWith("/") ? imageUrl.substring(1) : imageUrl;
            Path localFile = Paths.get("src", "main", "resources").resolve(cleanPath);
            if (Files.exists(localFile)) {
                return new Image(localFile.toUri().toString(), 46, 46, true, true);
            }
            InputStream is = getClass().getResourceAsStream(imageUrl.startsWith("/") ? imageUrl : "/" + imageUrl);
            if (is != null) {
                return new Image(is, 46, 46, true, true);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void initCartColumns() {
        colCartName.setCellValueFactory(cellData ->
                new ReadOnlyObjectWrapper<>(cellData.getValue().getItemName()));

        colCartQty.setCellValueFactory(cellData ->
                new ReadOnlyObjectWrapper<>(cellData.getValue()));
        colCartQty.setStyle("-fx-alignment: CENTER;");
        colCartQty.setCellFactory(col -> new TableCell<>() {
            private final Button btnMinus = new Button("-");
            private final Label lblQty = new Label();
            private final Button btnPlus = new Button("+");
            private final HBox box = new HBox(4, btnMinus, lblQty, btnPlus);

            {
                box.setAlignment(Pos.CENTER);
                btnMinus.setOnAction(e -> {
                    CartItem item = getItem();
                    if (item == null) return;
                    if (item.getQuantity() <= 1) {
                        cartData.remove(item);
                    } else {
                        item.setQuantity(item.getQuantity() - 1);
                    }
                    tblCart.refresh();
                    updateCartTotal();
                });
                btnPlus.setOnAction(e -> {
                    CartItem item = getItem();
                    if (item == null) return;
                    if (item.getQuantity() + 1 > item.getMaxStock()) {
                        AlertUtil.showWarning("Vượt quá tồn kho",
                                "Tồn kho tối đa của sản phẩm này là " + item.getMaxStock() + ".");
                        return;
                    }
                    item.setQuantity(item.getQuantity() + 1);
                    tblCart.refresh();
                    updateCartTotal();
                });
            }

            @Override
            protected void updateItem(CartItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    lblQty.setText(String.valueOf(item.getQuantity()));
                    setGraphic(box);
                }
            }
        });

        colCartPrice.setCellValueFactory(cellData ->
                new ReadOnlyObjectWrapper<>(FormatUtil.formatCurrency(
                        OrderBUS.calculateSubtotal(
                                cellData.getValue().getUnitPrice(),
                                cellData.getValue().getQuantity(),
                                parseDiscountSafe()
                        )
                )));
        colCartPrice.setStyle("-fx-alignment: CENTER-RIGHT;");

        colCartAction.setCellFactory(col -> new TableCell<>() {
            private final Button btnRemove = new Button("X");
            {
                btnRemove.getStyleClass().add("app-btn-danger-outline");
                btnRemove.setOnAction(e -> {
                    cartData.remove(getTableView().getItems().get(getIndex()));
                    updateCartTotal();
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnRemove);
                setAlignment(Pos.CENTER);
            }
        });

        tblCart.setItems(cartData);
    }

    private void loadCategories() {
        try {
            List<CategoryDTO> list = categoryBUS.getAllCategories();
            CategoryDTO all = new CategoryDTO(0, "Tất cả danh mục", "");
            ObservableList<CategoryDTO> cats = FXCollections.observableArrayList();
            cats.add(all);
            cats.addAll(list);
            cbCategoryFilter.setItems(cats);
            cbCategoryFilter.getSelectionModel().selectFirst();
            cbCategoryFilter.setConverter(new StringConverter<>() {
                @Override
                public String toString(CategoryDTO c) {
                    return c == null ? "" : c.getCategoryName();
                }

                @Override
                public CategoryDTO fromString(String string) {
                    return null;
                }
            });
        } catch (Exception e) {
            AlertUtil.showError("Lỗi tải danh mục", e.getMessage());
        }
    }

    private void loadCustomers() {
        if (cbCustomer == null) return;
        try {
            List<CustomerDTO> customers = customerBUS.getAllCustomers();
            ObservableList<CustomerDTO> items = FXCollections.observableArrayList();
            items.add(null); // đại diện cho Khách vãng lai
            items.addAll(customers);
            cbCustomer.setItems(items);
            cbCustomer.getSelectionModel().selectFirst();
            cbCustomer.setConverter(new StringConverter<>() {
                @Override
                public String toString(CustomerDTO c) {
                    if (c == null) return "Khách vãng lai";
                    return formatCustomerLabel(c);
                }

                @Override
                public CustomerDTO fromString(String string) {
                    return null;
                }
            });
        } catch (BusinessException ignored) {
            cbCustomer.setItems(FXCollections.observableArrayList((CustomerDTO) null));
            cbCustomer.getSelectionModel().selectFirst();
        } catch (Exception e) {
            AlertUtil.showError("Lỗi tải khách hàng", e.getMessage());
        }
    }

    private String formatCustomerLabel(CustomerDTO c) {
        String name = safeStr(c.getFullName());
        String phone = safeStr(c.getPhone());
        if (name.isBlank()) {
            UserDTO u = customerBUS.getUserOfCustomer(c);
            if (u != null) {
                name = safeStr(u.getFullName());
                if (phone.isBlank()) phone = safeStr(u.getPhone());
            }
        }
        String level = safeStr(c.getMembershipLevel());
        String tierTag = level.isBlank() ? "" : " [" + level + "]";
        if (!name.isBlank()) {
            return name + (phone.isBlank() ? "" : " - " + phone) + tierTag;
        }
        return "Khách #" + c.getCustomerId() + tierTag;
    }

    /** Tạo nhanh khách hàng ngay tại quầy thu ngân POS (không cần thoát màn hình). */
    @FXML
    private void onQuickAddCustomer() {
        Dialog<CustomerDTO> dialog = new Dialog<>();
        dialog.setTitle("Thêm nhanh khách hàng tại quầy");
        dialog.setHeaderText("Lưu thông tin khách hàng để tích điểm & bảo hành (không cần tài khoản đăng nhập)");
        if (rootView != null && rootView.getScene() != null) {
            dialog.initOwner(rootView.getScene().getWindow());
        }

        ButtonType saveBtnType = new ButtonType("Lưu & Chọn khách", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveBtnType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(12));

        TextField txtName = new TextField();
        txtName.setPromptText("VD: Trần Minh Tuấn");
        TextField txtPhone = new TextField();
        txtPhone.setPromptText("10 chữ số (VD: 0901234567)");

        grid.add(new Label("Họ tên khách *:"), 0, 0);
        grid.add(txtName, 1, 0);
        grid.add(new Label("Số điện thoại *:"), 0, 1);
        grid.add(txtPhone, 1, 1);
        dialog.getDialogPane().setContent(grid);

        Button btnSave = (Button) dialog.getDialogPane().lookupButton(saveBtnType);
        btnSave.addEventFilter(ActionEvent.ACTION, ev -> {
            try {
                CustomerDTO created = customerBUS.quickAddCustomer(txtName.getText(), txtPhone.getText());
                dialog.setResult(created);
            } catch (BusinessException ex) {
                AlertUtil.showWarning("Thông tin chưa hợp lệ", ex.getMessage());
                ev.consume();
            } catch (Exception ex) {
                AlertUtil.showError("Lỗi tạo khách hàng", ex.getMessage());
                ev.consume();
            }
        });

        dialog.showAndWait().ifPresent(created -> {
            loadCustomers();
            for (CustomerDTO item : cbCustomer.getItems()) {
                if (item != null && item.getCustomerId() == created.getCustomerId()) {
                    cbCustomer.getSelectionModel().select(item);
                    break;
                }
            }
            AlertUtil.showInfo("Thành công", "Đã thêm và chọn khách hàng: " + created.getFullName());
        });
    }

    private void loadCatalogData() {
        com.phonestore.dto.ProductFilter filter = new com.phonestore.dto.ProductFilter();
        String kw = txtSearchProduct.getText();
        if (kw != null && !kw.isBlank()) {
            filter.setKeyword(kw.trim());
        }
        CategoryDTO cat = cbCategoryFilter.getValue();
        if (cat != null && cat.getCategoryId() > 0) {
            filter.setCategoryId(cat.getCategoryId());
        }

        try {
            List<ProductListItemDTO> all = productBUS.searchProducts(filter);
            // Nếu từ khóa tìm theo màu/RAM/chip thì lọc bổ sung ở client
            if (kw != null && !kw.isBlank()) {
                String k = kw.trim().toLowerCase(Locale.ROOT);
                com.phonestore.dto.ProductFilter noKwFilter = new com.phonestore.dto.ProductFilter();
                if (cat != null && cat.getCategoryId() > 0) noKwFilter.setCategoryId(cat.getCategoryId());
                all = productBUS.searchProducts(noKwFilter).stream().filter(p -> {
                    String hay = (safeStr(p.getProductName()) + " " + safeStr(p.getRam()) + " "
                            + safeStr(p.getStorage()) + " " + safeStr(p.getColor()) + " "
                            + safeStr(p.getProcessor())).toLowerCase(Locale.ROOT);
                    return hay.contains(k);
                }).toList();
            }
            catalogData.setAll(all);
            tblCatalog.setItems(catalogData);
        } catch (Exception e) {
            AlertUtil.showError("Lỗi tải sản phẩm", e.getMessage());
        }
    }

    private boolean isSellable(ProductListItemDTO product) {
        if (product == null) return false;
        if (product.getStockQuantity() <= 0) return false;
        String status = readStatusSafe(product);
        return status == null || status.isBlank() || SPEC_STATUS_ON_SALE.equalsIgnoreCase(status.trim());
    }

    private String readStatusSafe(ProductListItemDTO product) {
        for (String method : new String[]{"getStatus", "getSpecStatus"}) {
            try {
                Method m = product.getClass().getMethod(method);
                Object val = m.invoke(product);
                if (val != null) return String.valueOf(val);
            } catch (Exception ignored) {
            }
        }
        return SPEC_STATUS_ON_SALE;
    }

    private void addToCart(ProductListItemDTO product) {
        if (product == null) return;
        if (!isSellable(product)) {
            AlertUtil.showWarning("Không thể thêm sản phẩm",
                    "Sản phẩm hiện hết hàng hoặc ngừng bán.");
            return;
        }

        for (CartItem item : cartData) {
            if (item.getSpecId() == product.getSpecId()) {
                if (item.getQuantity() + 1 > product.getStockQuantity()) {
                    AlertUtil.showWarning("Vượt quá tồn kho",
                            "Số lượng sản phẩm trong kho không đủ (tồn: " + product.getStockQuantity() + ").");
                    return;
                }
                item.setQuantity(item.getQuantity() + 1);
                tblCart.refresh();
                updateCartTotal();
                return;
            }
        }

        String label = product.getProductName() + " (" + safeStr(product.getRam()) + "/"
                + safeStr(product.getStorage()) + " - " + safeStr(product.getColor()) + ")";
        cartData.add(new CartItem(product.getSpecId(), label, product.getPrice(), 1, product.getStockQuantity()));
        updateCartTotal();
    }

    private BigDecimal getGrossTotal() {
        return cartData.stream()
                .map(CartItem::getGrossSubTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal getNetTotal(BigDecimal discountPercent) {
        return cartData.stream()
                .map(item -> OrderBUS.calculateSubtotal(item.getUnitPrice(), item.getQuantity(), discountPercent))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal parseDiscountSafe() {
        if (txtDiscountPercent == null) return BigDecimal.ZERO;
        String raw = txtDiscountPercent.getText();
        if (raw == null || raw.isBlank()) return BigDecimal.ZERO;
        try {
            BigDecimal val = new BigDecimal(raw.trim());
            if (val.compareTo(BigDecimal.ZERO) < 0 || val.compareTo(HUNDRED) > 0) {
                return BigDecimal.ZERO;
            }
            return val;
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private void updateCartTotal() {
        BigDecimal gross = getGrossTotal();
        BigDecimal net = getNetTotal(parseDiscountSafe());
        if (lblGrossTotal != null) {
            lblGrossTotal.setText(FormatUtil.formatCurrency(gross));
        }
        lblSubTotal.setText(FormatUtil.formatCurrency(net));
        tblCart.refresh();
        calculateChange();
    }

    private void calculateChange() {
        BigDecimal total = getNetTotal(parseDiscountSafe());
        String paidStr = txtCashPaid.getText();
        if (paidStr == null || paidStr.isBlank()) {
            lblChangeReturn.setText("0₫");
            return;
        }
        try {
            BigDecimal paid = new BigDecimal(paidStr.trim());
            BigDecimal change = paid.subtract(total);
            lblChangeReturn.setText(
                    FormatUtil.formatCurrency(change.compareTo(BigDecimal.ZERO) >= 0 ? change : BigDecimal.ZERO)
            );
        } catch (NumberFormatException e) {
            lblChangeReturn.setText("0₫");
        }
    }

    private Integer resolveCurrentStaffId() {
        UserDTO currentUser = SessionManager.getCurrentUser();
        if (currentUser == null) return null;
        for (String methodName : new String[]{"getStaffId", "getUserId", "getId"}) {
            try {
                Method m = currentUser.getClass().getMethod(methodName);
                Object val = m.invoke(currentUser);
                if (val instanceof Number n && n.intValue() > 0) {
                    return n.intValue();
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    @FXML
    private void onCheckout() {
        if (cartData.isEmpty()) {
            AlertUtil.showWarning("Giỏ hàng trống", "Vui lòng chọn ít nhất một sản phẩm để thanh toán.");
            return;
        }

        BigDecimal discountPercent = parseDiscountSafe();
        BigDecimal totalAmount = getNetTotal(discountPercent);
        String paymentMethod = (cbPaymentMethod != null && cbPaymentMethod.getValue() != null)
                ? cbPaymentMethod.getValue()
                : OrderBUS.PAYMENT_CASH;

        String paidStr = txtCashPaid.getText() == null ? "" : txtCashPaid.getText().trim();
        if (OrderBUS.PAYMENT_CASH.equals(paymentMethod) || !paidStr.isEmpty()) {
            if (paidStr.isEmpty()) {
                AlertUtil.showWarning("Thiếu tiền thanh toán", "Vui lòng nhập số tiền khách đưa.");
                return;
            }
            try {
                BigDecimal paid = new BigDecimal(paidStr);
                if (paid.compareTo(totalAmount) < 0) {
                    AlertUtil.showWarning(
                            "Tiền khách đưa chưa đủ",
                            "Tổng thanh toán là " + FormatUtil.formatCurrency(totalAmount)
                                    + ", khách mới đưa " + FormatUtil.formatCurrency(paid) + "."
                    );
                    return;
                }
            } catch (NumberFormatException e) {
                AlertUtil.showWarning("Số tiền không hợp lệ", "Vui lòng nhập số tiền khách đưa hợp lệ.");
                return;
            }
        }

        try {
            CustomerDTO selectedCustomer = (cbCustomer != null) ? cbCustomer.getValue() : null;
            Integer customerId = (selectedCustomer != null) ? selectedCustomer.getCustomerId() : null;
            Integer staffId = resolveCurrentStaffId();

            String rawNote = (txtOrderNote != null && !txtOrderNote.getText().isBlank())
                    ? txtOrderNote.getText().trim()
                    : "Bán hàng trực tiếp tại quầy";

            List<OrderDetailDTO> details = new ArrayList<>();
            for (CartItem item : cartData) {
                OrderDetailDTO d = new OrderDetailDTO();
                d.setSpecId(item.getSpecId());
                d.setQuantity(item.getQuantity());
                d.setDiscountPercent(discountPercent);
                details.add(d);
            }

            orderBUS.createOrder(customerId, staffId, paymentMethod, rawNote, details, true);

            AlertUtil.showInfo("Thành công", "Thanh toán và tạo hóa đơn thành công!");
            cartData.clear();
            if (txtCashPaid != null) txtCashPaid.clear();
            if (txtOrderNote != null) txtOrderNote.clear();
            if (cbCustomer != null) cbCustomer.getSelectionModel().selectFirst();
            applyAutoDiscountByCustomer(null);
            loadCustomers();
            loadCatalogData();
        } catch (BusinessException be) {
            AlertUtil.showWarning("Lỗi thanh toán", be.getMessage());
        } catch (Exception ex) {
            AlertUtil.showError("Lỗi hệ thống", ex.getMessage());
        }
    }

    private String safeStr(String s) {
        return s == null ? "" : s;
    }

    public static class CartItem {
        private final int specId;
        private final String itemName;
        private final BigDecimal unitPrice;
        private final int maxStock;
        private int quantity;

        public CartItem(int specId, String itemName, BigDecimal unitPrice, int quantity, int maxStock) {
            this.specId = specId;
            this.itemName = itemName;
            this.unitPrice = unitPrice;
            this.quantity = quantity;
            this.maxStock = maxStock;
        }

        public int getSpecId() { return specId; }
        public String getItemName() { return itemName; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public int getMaxStock() { return maxStock; }
        public int getQuantity() { return quantity; }
        public void setQuantity(int quantity) { this.quantity = quantity; }

        public BigDecimal getGrossSubTotal() {
            return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(0, RoundingMode.HALF_UP);
        }
    }
}