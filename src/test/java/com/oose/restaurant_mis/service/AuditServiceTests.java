package com.oose.restaurant_mis.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oose.restaurant_mis.entity.AuditLog;
import com.oose.restaurant_mis.entity.Category;
import com.oose.restaurant_mis.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AuditServiceTests {
    @Mock private AuditLogRepository repository;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();
    @InjectMocks private AuditService service;

    @Test
    void snapshotKeepsTheOldValueWhenTheSameEntityIsModified() {
        Category category = new Category();
        category.setName("Khai vị");
        Object before = service.snapshot(category);
        category.setName("Món khai vị");
        service.log(null, "UPDATE", "Category", 1, before, category);

        ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(saved.capture());
        assertTrue(saved.getValue().getOldValue().contains("\"Khai vị\""));
        assertTrue(saved.getValue().getNewValue().contains("\"Món khai vị\""));
        assertNull(service.snapshot(null));
    }
}
