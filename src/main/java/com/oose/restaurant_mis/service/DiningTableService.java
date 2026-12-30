package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.DiningTable;
import com.oose.restaurant_mis.enums.TableStatus;
import com.oose.restaurant_mis.repository.DiningTableRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DiningTableService {
    private static final int MAX_CAPACITY = 100;
    @Autowired private DiningTableRepository tableRepository;

    public Page<DiningTable> getTablesPage(int page, int size) {
        return tableRepository.findAll(PageRequest.of(page, size));
    }

    public Page<DiningTable> searchTables(String code, TableStatus status, Integer capacity, int page, int size) {
        return tableRepository.searchTables(code, status, capacity, PageRequest.of(page, size));
    }

    public List<DiningTable> getAllTables() {
        return tableRepository.findAll();
    }

    public DiningTable getById(Integer id) {
        return tableRepository.findById(id).orElse(new DiningTable());
    }

    /**
     * Kiểm tra thông tin admin nhập khi thêm hoặc sửa bàn.
     * @throws IllegalArgumentException kèm thông báo hiển thị được cho người dùng
     */
    public void validate(DiningTable table) {
        Integer id = table.getTableId();
        if (id != null && !tableRepository.existsById(id)) {
            throw new IllegalArgumentException("Bàn này không còn tồn tại!");
        }
        table.setTableName(InputValidator.requireText(table.getTableName(), "Tên bàn", 20));
        table.setTableCode(InputValidator.requireText(table.getTableCode(), "Mã bàn", 10));
        table.setZone(InputValidator.optionalText(table.getZone(), "Khu vực", 50));
        InputValidator.requireRange(table.getCapacity(), "Sức chứa", 1, MAX_CAPACITY);
        // Thông báo cho phục vụ chỉ ghi tên bàn, hai bàn trùng tên sẽ gây nhầm
        if (id == null ? tableRepository.existsByTableName(table.getTableName())
                : tableRepository.existsByTableNameAndTableIdNot(table.getTableName(), id)) {
            throw new IllegalArgumentException("Tên bàn này đã tồn tại! Vui lòng chọn tên khác.");
        }
    }

    public void save(DiningTable table) {
        tableRepository.save(table);
    }

    public void delete(Integer id) {
        tableRepository.deleteById(id);
    }
}