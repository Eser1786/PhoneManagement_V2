package com.phonestore.dto;

public class ProductDTO {
    private int productId;
    private String name;
    private Integer brandId;
    private Integer categoryId;
    private String description;
    private String imageUrl;

    public ProductDTO() {}

    public ProductDTO(int productId, String name, Integer brandId, Integer categoryId, String description) {
        this(productId, name, brandId, categoryId, description, null);
    }

    public ProductDTO(int productId, String name, Integer brandId, Integer categoryId, String description, String imageUrl) {
        this.productId = productId;
        this.name = name;
        this.brandId = brandId;
        this.categoryId = categoryId;
        this.description = description;
        this.imageUrl = imageUrl;
    }

    public int getProductId() { return productId; }
    public void setProductId(int productId) { this.productId = productId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getBrandId() { return brandId; }
    public void setBrandId(Integer brandId) { this.brandId = brandId; }
    public Integer getCategoryId() { return categoryId; }
    public void setCategoryId(Integer categoryId) { this.categoryId = categoryId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
}