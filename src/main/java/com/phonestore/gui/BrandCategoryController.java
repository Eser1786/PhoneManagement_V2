package com.phonestore.gui;

import com.phonestore.bus.AuthBUS;
import com.phonestore.bus.BrandBUS;
import com.phonestore.bus.CategoryBUS;
import com.phonestore.dto.BrandDTO;
import com.phonestore.dto.CategoryDTO;
import com.phonestore.exception.BusinessException;
import com.phonestore.gui.component.CrudPanel;
import com.phonestore.util.PermissionNames;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

public class BrandCategoryController {

    private static final String DB_ERROR = "Không kết nối được cơ sở dữ liệu. Vui lòng thử lại.";
    private static final String BRAND_IMAGE_DIR = "images/brands/";

    private final BrandBUS brandBUS = new BrandBUS();
    private final CategoryBUS categoryBUS = new CategoryBUS();
    private final AuthBUS authBUS = new AuthBUS();
    private final Map<String, Image> brandLogoCache = new HashMap<>();

    @FXML private HBox panels;

    private CrudPanel<BrandDTO> brandPanel;
    private CrudPanel<CategoryDTO> categoryPanel;

    @FXML
    private void initialize() {
        buildBrandPanel();
        buildCategoryPanel();

        panels.getChildren().addAll(brandPanel, categoryPanel);
        for (Node n : panels.getChildren()) {
            ((Region) n).setPrefWidth(0);
            HBox.setHgrow(n, Priority.ALWAYS);
        }

        reloadBrands();
        reloadCategories();
    }

    // =====================================================
    // THƯƠNG HIỆU
    // =====================================================

    private void buildBrandPanel() {
        brandPanel = new CrudPanel<BrandDTO>("THƯƠNG HIỆU", "Thêm thương hiệu",
                "Tìm kiếm thương hiệu...", "thương hiệu", 6,
                b -> b.getBrandName() + " " + nz(b.getCountry()) + " " + nz(b.getDescription()));

        brandPanel.getStyleClass().add("brand-panel");
        brandPanel.addIndexColumn(36);
        brandPanel.addNodeColumn("LOGO", 54, this::buildLogo);
        brandPanel.addTextColumn("THƯƠNG HIỆU", 110, BrandDTO::getBrandName);
        brandPanel.addTextColumn("MÔ TẢ", 130, b -> nz(b.getDescription()));

        boolean canEdit = authBUS.hasPermission(PermissionNames.EDIT_PRODUCT);
        boolean canDelete = authBUS.hasPermission(PermissionNames.DELETE_PRODUCT);
        brandPanel.setAddVisible(authBUS.hasPermission(PermissionNames.ADD_PRODUCT));
        if (canEdit || canDelete) {
            brandPanel.addActionColumn(120, canEdit, canDelete);
        }

        brandPanel.setOnAdd(() -> showBrandForm(null));
        brandPanel.setOnEdit(this::showBrandForm);
        brandPanel.setOnDelete(this::deleteBrand);
    }

    private void reloadBrands() {
        brandLogoCache.clear();
        try {
            brandPanel.setItems(brandBUS.getAllBrands());
        } catch (BusinessException e) {
            showError(e.getMessage());
        } catch (RuntimeException e) {
            showError(DB_ERROR);
        }
    }

    private void showBrandForm(BrandDTO existing) {
        boolean isEdit = existing != null;

        TextField name = new TextField(isEdit ? nz(existing.getBrandName()) : "");
        TextField country = new TextField(isEdit ? nz(existing.getCountry()) : "");
        TextField logo = new TextField(isEdit ? nz(existing.getLogoUrl()) : "");
        TextArea desc = new TextArea(isEdit ? nz(existing.getDescription()) : "");

        name.setPromptText("Ví dụ: Apple");
        country.setPromptText("Ví dụ: Mỹ");
        logo.setPromptText("Chưa chọn logo...");
        logo.setEditable(false);
        desc.setPromptText("Mô tả ngắn về thương hiệu");
        desc.setPrefRowCount(3);
        desc.setWrapText(true);

        // Khung xem trước logo + nút Chọn ảnh từ máy
        ImageView preview = new ImageView();
        preview.setFitWidth(44);
        preview.setFitHeight(44);
        preview.setPreserveRatio(true);
        preview.setClip(new Circle(22, 22, 22));
        if (isEdit) {
            Image initImg = resolveBrandLogo(existing);
            if (initImg != null) preview.setImage(initImg);
        }

        Button btnChooseLogo = new Button("Chọn ảnh...");
        btnChooseLogo.getStyleClass().add("crud-btn-outline");
        btnChooseLogo.setOnAction(ev -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Chọn logo thương hiệu");
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("Hình ảnh (*.png, *.jpg, *.jpeg, *.webp)", "*.png", "*.jpg", "*.jpeg", "*.webp")
            );
            File chosen = chooser.showOpenDialog(panels.getScene().getWindow());
            if (chosen == null) return;

            try {
                String origName = chosen.getName();
                String ext = origName.contains(".") ? origName.substring(origName.lastIndexOf('.')) : ".png";
                String slug = toSlug(name.getText());
                String fileName = (slug.isBlank() ? "brand_" + System.currentTimeMillis() : slug + "_" + (System.currentTimeMillis() % 10000)) + ext;

                Path targetDir = Paths.get("src", "main", "resources", "images", "brands");
                Files.createDirectories(targetDir);
                Path targetFile = targetDir.resolve(fileName);
                Files.copy(chosen.toPath(), targetFile, StandardCopyOption.REPLACE_EXISTING);

                String relativePath = BRAND_IMAGE_DIR + fileName;
                logo.setText(relativePath);
                preview.setImage(new Image(targetFile.toUri().toString(), 80, 80, true, true));
            } catch (IOException ex) {
                showError("Không thể lưu file logo: " + ex.getMessage());
            }
        });

        Button btnClearLogo = new Button("Xóa");
        btnClearLogo.getStyleClass().add("crud-btn-outline");
        btnClearLogo.setOnAction(ev -> {
            logo.clear();
            preview.setImage(null);
        });

        HBox logoPickerBox = new HBox(8, preview, logo, btnChooseLogo, btnClearLogo);
        logoPickerBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(logo, Priority.ALWAYS);

        GridPane form = newForm();
        addRow(form, 0, "Tên thương hiệu *", name);
        addRow(form, 1, "Quốc gia *", country);
        addRow(form, 2, "Logo", logoPickerBox);
        addRow(form, 3, "Mô tả", desc);

        Label error = newErrorLabel();

        boolean saved = showForm(
                isEdit ? "Sửa thương hiệu" : "Thêm thương hiệu",
                isEdit ? "Lưu thay đổi" : "Thêm thương hiệu",
                new VBox(12, form, error), error,
                () -> {
                    BrandDTO dto = new BrandDTO();
                    if (isEdit) dto.setBrandId(existing.getBrandId());
                    dto.setBrandName(name.getText());
                    dto.setCountry(country.getText());
                    dto.setLogoUrl(logo.getText());
                    dto.setDescription(desc.getText());
                    try {
                        if (isEdit) brandBUS.updateBrand(dto);
                        else brandBUS.addBrand(dto);
                        return null;
                    } catch (BusinessException e) {
                        return e.getMessage();
                    } catch (RuntimeException e) {
                        return DB_ERROR;
                    }
                });

        if (saved) reloadBrands();
    }

    private void deleteBrand(BrandDTO brand) {
        if (!confirmDelete("thương hiệu \"" + brand.getBrandName() + "\"")) return;
        try {
            brandBUS.deleteBrand(brand.getBrandId());
            reloadBrands();
        } catch (BusinessException e) {
            showError(e.getMessage());
        } catch (RuntimeException e) {
            showError(DB_ERROR);
        }
    }

    // =====================================================
    // DANH MỤC
    // =====================================================

    private void buildCategoryPanel() {
        categoryPanel = new CrudPanel<CategoryDTO>("DANH MỤC", "Thêm danh mục",
                "Tìm kiếm danh mục...", "danh mục", 5,
                c -> c.getCategoryName() + " " + nz(c.getDescription()));
        categoryPanel.getStyleClass().add("category-panel");

        categoryPanel.addIndexColumn(50);
        categoryPanel.addTextColumn("TÊN DANH MỤC", 150, CategoryDTO::getCategoryName);
        categoryPanel.addTextColumn("MÔ TẢ", 200, c -> nz(c.getDescription()));

        boolean canEdit = authBUS.hasPermission(PermissionNames.EDIT_PRODUCT);
        boolean canDelete = authBUS.hasPermission(PermissionNames.DELETE_PRODUCT);
        categoryPanel.setAddVisible(authBUS.hasPermission(PermissionNames.ADD_PRODUCT));
        if (canEdit || canDelete) {
            categoryPanel.addActionColumn(120, canEdit, canDelete);
        }

        categoryPanel.setOnAdd(() -> showCategoryForm(null));
        categoryPanel.setOnEdit(this::showCategoryForm);
        categoryPanel.setOnDelete(this::deleteCategory);
    }

    private void reloadCategories() {
        try {
            categoryPanel.setItems(categoryBUS.getAllCategories());
        } catch (BusinessException e) {
            showError(e.getMessage());
        } catch (RuntimeException e) {
            showError(DB_ERROR);
        }
    }

    private void showCategoryForm(CategoryDTO existing) {
        boolean isEdit = existing != null;

        TextField name = new TextField(isEdit ? nz(existing.getCategoryName()) : "");
        TextArea desc = new TextArea(isEdit ? nz(existing.getDescription()) : "");
        name.setPromptText("Ví dụ: Flagship");
        desc.setPromptText("Mô tả ngắn về danh mục");
        desc.setPrefRowCount(3);
        desc.setWrapText(true);

        GridPane form = newForm();
        addRow(form, 0, "Tên danh mục *", name);
        addRow(form, 1, "Mô tả", desc);

        Label error = newErrorLabel();

        boolean saved = showForm(
                isEdit ? "Sửa danh mục" : "Thêm danh mục",
                isEdit ? "Lưu thay đổi" : "Thêm danh mục",
                new VBox(12, form, error), error,
                () -> {
                    CategoryDTO dto = new CategoryDTO();
                    if (isEdit) dto.setCategoryId(existing.getCategoryId());
                    dto.setCategoryName(name.getText());
                    dto.setDescription(desc.getText());
                    try {
                        if (isEdit) categoryBUS.updateCategory(dto);
                        else categoryBUS.addCategory(dto);
                        return null;
                    } catch (BusinessException e) {
                        return e.getMessage();
                    } catch (RuntimeException e) {
                        return DB_ERROR;
                    }
                });

        if (saved) reloadCategories();
    }

    private void deleteCategory(CategoryDTO category) {
        if (!confirmDelete("danh mục \"" + category.getCategoryName() + "\"")) return;
        try {
            categoryBUS.deleteCategory(category.getCategoryId());
            reloadCategories();
        } catch (BusinessException e) {
            showError(e.getMessage());
        } catch (RuntimeException e) {
            showError(DB_ERROR);
        }
    }

    // =====================================================
    // LOGO TRÒN
    // =====================================================

    private Node buildLogo(BrandDTO brand) {
        double size = 40;
        StackPane box = new StackPane();
        box.setMinSize(size, size);
        box.setMaxSize(size, size);

        Image img = resolveBrandLogo(brand);
        if (img != null) {
            ImageView view = new ImageView(img);
            view.setFitWidth(size);
            view.setFitHeight(size);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            view.setClip(new Circle(size / 2, size / 2, size / 2));
            box.getChildren().add(view);
        } else {
            String text = nz(brand.getBrandName());
            Label letter = new Label(text.isEmpty() ? "?" : text.substring(0, 1).toUpperCase());
            letter.getStyleClass().add("crud-logo-letter");
            box.getStyleClass().add("crud-logo-fallback");
            box.getChildren().add(letter);
        }
        return box;
    }

    private Image resolveBrandLogo(BrandDTO brand) {
        if (brand == null) return null;
        String cacheKey = brand.getBrandId() + "|" + nz(brand.getLogoUrl()) + "|" + nz(brand.getBrandName());
        if (brandLogoCache.containsKey(cacheKey)) {
            return brandLogoCache.get(cacheKey);
        }

        List<String> candidates = new ArrayList<>();
        String explicitPath = nz(brand.getLogoUrl()).trim();
        if (!explicitPath.isBlank()) {
            String clean = explicitPath.startsWith("/") ? explicitPath.substring(1) : explicitPath;
            candidates.add(clean);
            if (!clean.contains("/")) {
                candidates.add(BRAND_IMAGE_DIR + clean);
            }
        }

        String slug = toSlug(brand.getBrandName());
        if (!slug.isBlank()) {
            for (String ext : new String[]{".png", ".jpg", ".jpeg", ".webp"}) {
                candidates.add(BRAND_IMAGE_DIR + slug + ext);
            }
        }

        for (String candidate : candidates) {
            Image loaded = loadLogoImage(candidate);
            if (loaded != null) {
                brandLogoCache.put(cacheKey, loaded);
                return loaded;
            }
        }

        brandLogoCache.put(cacheKey, null);
        return null;
    }

    private Image loadLogoImage(String path) {
        if (path == null || path.isBlank()) return null;
        String p = path.trim();
        if (p.startsWith("/")) p = p.substring(1);

        // 1. Ưu tiên đọc từ thư mục src/main/resources để ảnh mới chọn hiện ngay không cần rebuild
        Path localFile = Paths.get("src", "main", "resources").resolve(p);
        if (Files.exists(localFile)) {
            Image img = new Image(localFile.toUri().toString(), 80, 80, true, true);
            if (!img.isError()) return img;
        }

        // 2. Fallback đọc từ classpath resources
        try (InputStream in = getClass().getResourceAsStream("/" + p)) {
            if (in == null) return null;
            Image img = new Image(in, 80, 80, true, true);
            return img.isError() ? null : img;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String toSlug(String input) {
        if (input == null || input.isBlank()) return "";
        String normalized = Normalizer.normalize(input.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return normalized
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
    }

    // =====================================================
    // HỘP THOẠI VÀ HÀM PHỤ
    // =====================================================

    private boolean showForm(String title, String saveText, Region content, Label error,
                             Supplier<String> onSave) {
        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.setTitle(title);
        dlg.initOwner(panels.getScene().getWindow());

        DialogPane pane = dlg.getDialogPane();
        pane.getStylesheets().add(CrudPanel.STYLESHEET);
        pane.getStyleClass().add("crud-dialog");
        content.setPrefWidth(460);
        pane.setContent(content);

        ButtonType saveType = new ButtonType(saveText, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        pane.getButtonTypes().addAll(saveType, cancelType);

        Button saveBtn = (Button) pane.lookupButton(saveType);
        saveBtn.addEventFilter(ActionEvent.ACTION, ev -> {
            String msg = onSave.get();
            if (msg != null) {
                error.setText(msg);
                error.setVisible(true);
                ev.consume();
            }
        });

        return dlg.showAndWait().filter(b -> b == saveType).isPresent();
    }

    private boolean confirmDelete(String what) {
        ButtonType yes = new ButtonType("Xóa", ButtonBar.ButtonData.OK_DONE);
        ButtonType no = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Bạn có chắc muốn xóa " + what + "?", yes, no);
        alert.setTitle("Xác nhận xóa");
        alert.setHeaderText(null);
        return alert.showAndWait().filter(b -> b == yes).isPresent();
    }

    private void showError(String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
            alert.setTitle("Thông báo");
            alert.setHeaderText(null);
            alert.showAndWait();
        });
    }

    private GridPane newForm() {
        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(12);
        return form;
    }

    private void addRow(GridPane form, int row, String labelText, Node field) {
        Label label = new Label(labelText);
        label.getStyleClass().add("crud-form-label");
        label.setMinWidth(120);
        GridPane.setHgrow(field, Priority.ALWAYS);
        form.addRow(row, label, field);
    }

    private Label newErrorLabel() {
        Label error = new Label();
        error.getStyleClass().add("crud-error");
        error.setWrapText(true);
        error.setMaxWidth(Double.MAX_VALUE);
        error.managedProperty().bind(error.visibleProperty());
        error.setVisible(false);
        return error;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}