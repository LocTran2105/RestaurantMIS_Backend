package com.oose.restaurant_mis.service.ai;

import com.oose.restaurant_mis.entity.MenuItem;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AllergyGuardTests {
    private static MenuItem dish(String name, String allergens, String description) {
        MenuItem item = new MenuItem(1, null, name, 1000.0, null, true, description);
        item.setAllergens(allergens);
        return item;
    }

    private static boolean conflicts(MenuItem item, String message) {
        return !AllergyGuard.conflicts(item, AllergyGuard.detect(message)).isEmpty();
    }

    @Test
    void detectsGroupsInVietnameseEnglishAndUnaccentedText() {
        assertEquals(Set.of("Giáp xác"), AllergyGuard.detect("Con tôi DỊ ỨNG tôm"));
        assertEquals(Set.of("Giáp xác"), AllergyGuard.detect("toi di ung tom"));
        assertEquals(Set.of("Giáp xác"), AllergyGuard.detect("I'm allergic to shrimp"));
        assertEquals(Set.of("Giáp xác", "Nhuyễn thể", "Cá"), AllergyGuard.detect("mình dị ứng hải sản"));
        assertEquals(Set.of("Sữa", "Trứng"), AllergyGuard.detect("bé không ăn được sữa và trứng"));
    }

    @Test
    void ignoresMessagesNotAboutAllergyAndSimilarWords() {
        assertTrue(AllergyGuard.detect("cho 2 phần tôm nướng").isEmpty());
        assertEquals(Set.of("Sữa"), AllergyGuard.detect("Tôi dị ứng sữa, các món cà phê thì sao?"));
    }

    @Test
    void matchesWholeAllergenGroup() {
        assertTrue(conflicts(dish("Súp bắp cua", null, null), "tôi dị ứng tôm"));
        assertTrue(conflicts(dish("Mì xào giòn hải sản", "Gluten, Hải sản", null), "tôi dị ứng tôm"));
        assertTrue(conflicts(dish("Món đặc biệt", "Giáp xác", null), "tôi dị ứng cua"));
        assertTrue(conflicts(dish("Cánh gà", null, "chiên nước mắm"), "tôi dị ứng cá"));
        assertFalse(conflicts(dish("Sườn non nướng BBQ", null, "Sườn heo nướng"), "tôi dị ứng tôm"));
        assertFalse(conflicts(dish("Cà phê đá", null, "các loại hạt"), "tôi dị ứng cá"));
        assertFalse(conflicts(dish("Súp bắp cua", null, null), "tôi thích tôm"));
    }
}
