package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.Category;
import com.oose.restaurant_mis.entity.MenuItem;
import com.oose.restaurant_mis.repository.CategoryRepository;
import com.oose.restaurant_mis.repository.MenuItemRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MenuItemService {
    @Autowired private MenuItemRepository dishRepository;
    @Autowired private CategoryRepository categoryRepository;


    public Page<MenuItem> getDishesPage(int page, int size) {
        return dishRepository.findAll(PageRequest.of(page, size));
    }

    public Page<MenuItem> searchDishes(String keyword, Integer categoryId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        boolean hasKeyword = (keyword != null && !keyword.trim().isEmpty());
        boolean hasCategory = (categoryId != null && categoryId > 0);

        if (hasKeyword && hasCategory) {
            return dishRepository.findByNameContainingIgnoreCaseAndCategory_CategoryId(keyword.trim(), categoryId, pageable);
        } else if (hasKeyword) {
            return dishRepository.findByNameContainingIgnoreCase(keyword.trim(), pageable);
        } else if (hasCategory) {
            return dishRepository.findByCategory_CategoryId(categoryId, pageable);
        } else {
            return dishRepository.findAll(pageable);
        }
    }

    public List<MenuItem> getAllActiveItems() {
        return dishRepository.findByIsAvailableTrue();
    }

    public List<MenuItem> getAllMenuItems() { return dishRepository.findAll(); }

    public MenuItem getById(Integer id) { return dishRepository.findById(id).orElse(new MenuItem()); }

    /** @throws IllegalArgumentException kèm thông báo hiển thị được cho người dùng */
    public void validate(MenuItem dish) {
        if (dish.getItemId() != null && !dishRepository.existsById(dish.getItemId())) {
            throw new IllegalArgumentException("Món ăn này không còn tồn tại!");
        }
        dish.setName(InputValidator.requireText(dish.getName(), "Tên món ăn", 150));
        Integer categoryId = dish.getCategory() == null ? null : dish.getCategory().getCategoryId();
        if (categoryId == null || !categoryRepository.existsById(categoryId)) {
            throw new IllegalArgumentException("Vui lòng chọn loại món!");
        }
        Double price = dish.getPrice();
        // Viết theo chiều "không đạt thì chặn" để giá trị NaN cũng bị chặn
        if (price == null || !(price >= 1 && price <= InputValidator.MAX_MONEY)) {
            throw new IllegalArgumentException("Giá bán phải từ 1đ đến 99.999.999đ!");
        }
        if (price % 1 != 0) throw new IllegalArgumentException("Giá bán phải là số nguyên, không có phần lẻ!");
        dish.setDescription(InputValidator.optionalText(dish.getDescription(), "Mô tả", 2000));
        dish.setIngredients(InputValidator.optionalText(dish.getIngredients(), "Thành phần chính", 500));
        dish.setAllergens(InputValidator.optionalText(dish.getAllergens(), "Chất gây dị ứng", 255));
        if (dish.getSpiceLevel() != null) InputValidator.requireRange(dish.getSpiceLevel(), "Độ cay", 0, 3);
        if (dish.getServingSize() != null) InputValidator.requireRange(dish.getServingSize(), "Số người/phần", 1, 50);
    }

    public void save(MenuItem dish) {
        validate(dish);
        dishRepository.save(dish);
    }

    public void delete(Integer id) { dishRepository.deleteById(id); }

    public List<Category> getAllCategories() {
        return categoryRepository.findAll();
    }
}