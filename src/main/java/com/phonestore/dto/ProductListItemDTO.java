package com.phonestore.dto;

import java.math.BigDecimal;

public class ProductListItemDTO {
 
    private int specId;
    private int productId;
    private String productName;
    private String brandName;
    private String categoryName;
    private String imageUrl;
    private BigDecimal price;
    private int stockQuantity;
    private String ram;
    private String storage;
    private String color;
    private String screenSize;
    private String processor;
    private String battery;
    private String cameraMain;
    private String status;
    
    public ProductListItemDTO() {}

    public int getSpecId() { return specId; }
    public void setSpecId(int specId) { this.specId = specId; }
    public int getProductId() { return productId; }
    public void setProductId(int productId) { this.productId = productId; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public String getBrandName() { return brandName; }
    public void setBrandName(String brandName) { this.brandName = brandName; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public int getStockQuantity() { return stockQuantity; }
    public void setStockQuantity(int stockQuantity) { this.stockQuantity = stockQuantity; }
    public String getRam() { return ram; }
    public void setRam(String ram) { this.ram = ram; }
    public String getStorage() { return storage; }
    public void setStorage(String storage) { this.storage = storage; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public String getScreenSize() { return screenSize; }
    public void setScreenSize(String screenSize) { this.screenSize = screenSize; }
    public String getProcessor() { return processor; }
    public void setProcessor(String processor) { this.processor = processor; }
    public String getBattery() { return battery; }
    public void setBattery(String battery) { this.battery = battery; }
    public String getCameraMain() { return cameraMain; }
    public void setCameraMain(String cameraMain) { this.cameraMain = cameraMain; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}