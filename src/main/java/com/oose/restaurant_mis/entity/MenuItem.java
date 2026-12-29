package com.oose.restaurant_mis.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Entity
@Table(name = "menu_items")
public class MenuItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "item_id")
    private Integer itemId;

    @ManyToOne
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 150, unique = true)
    private String name;

    @Min(1)
    @Column(nullable = false)
    private Double price;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "is_available")
    private Boolean isAvailable = true;

    @Column(columnDefinition = "TEXT")
    private String description;

    // Thông tin cho trợ lý AI. NULL nghĩa là nhà hàng chưa khai báo, KHÔNG có nghĩa là "không có"
    @Column(length = 500)
    private String ingredients;

    @Column(length = 255)
    private String allergens;

    /** 0: không cay, 1: cay nhẹ, 2: cay vừa, 3: rất cay */
    @Min(0) @Max(3)
    @Column(name = "spice_level")
    private Integer spiceLevel;

    @Column(name = "is_vegetarian")
    private Boolean isVegetarian;

    /** Một phần phù hợp cho mấy người ăn */
    @Min(1)
    @Column(name = "serving_size")
    private Integer servingSize;

    // 1. Constructor không tham số
    public MenuItem() {}

    // 2. Constructor đầy đủ tham số
    public MenuItem(Integer itemId, Category category, String name, Double price, String imageUrl, Boolean isAvailable, String description) {
        this.itemId = itemId;
        this.category = category;
        this.name = name;
        this.price = price;
        this.imageUrl = imageUrl;
        this.isAvailable = isAvailable;
        this.description = description;
    }

    // 3. Getters và Setters
    public Integer getItemId() { return itemId; }
    public void setItemId(Integer itemId) { this.itemId = itemId; }

    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Double getPrice() { return price; }
    public void setPrice(Double price) { this.price = price; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public Boolean getIsAvailable() { return isAvailable; }
    public void setIsAvailable(Boolean available) { isAvailable = available; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getIngredients() { return ingredients; }
    public void setIngredients(String ingredients) { this.ingredients = blankToNull(ingredients); }

    public String getAllergens() { return allergens; }
    public void setAllergens(String allergens) { this.allergens = blankToNull(allergens); }

    public Integer getSpiceLevel() { return spiceLevel; }
    public void setSpiceLevel(Integer spiceLevel) { this.spiceLevel = spiceLevel; }

    public Boolean getIsVegetarian() { return isVegetarian; }
    public void setIsVegetarian(Boolean vegetarian) { isVegetarian = vegetarian; }

    public Integer getServingSize() { return servingSize; }
    public void setServingSize(Integer servingSize) { this.servingSize = servingSize; }

    // Ô bỏ trống trên form là "chưa khai báo"
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}