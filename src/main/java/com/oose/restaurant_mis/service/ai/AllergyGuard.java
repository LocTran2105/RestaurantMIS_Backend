package com.oose.restaurant_mis.service.ai;

import com.oose.restaurant_mis.entity.MenuItem;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Nhận ra chất khách báo dị ứng và món xung đột bằng code, vì AI đôi khi vẫn gợi ý nhầm dù đã được dặn.
 * Cố ý bắt rộng: loại nhầm một món còn hơn bỏ sót. Vẫn chỉ biết những gì nhà hàng đã khai báo.
 */
final class AllergyGuard {
    private static final List<String> TRIGGERS = List.of("dị ứng", "kiêng", "không ăn được", "allergy", "allergic", "allergies", "intolerant");
    private static final String SEAFOOD = "Hải sản";

    /** Nhóm chất gây dị ứng và các từ chỉ nó, dùng cho cả tin nhắn của khách lẫn dữ liệu món */
    private static final Map<String, List<String>> GROUPS = new LinkedHashMap<>();
    static {
        GROUPS.put("Giáp xác", List.of("giáp xác", "tôm", "tép", "cua", "ghẹ", "shrimp", "shrimps", "prawn", "prawns", "crab", "lobster", "crustacean", "crustaceans", "shellfish"));
        GROUPS.put("Nhuyễn thể", List.of("nhuyễn thể", "mực", "bạch tuộc", "nghêu", "ngao", "sò", "ốc", "hàu", "squid", "octopus", "clam", "clams", "oyster", "oysters", "shellfish"));
        GROUPS.put("Cá", List.of("cá", "nước mắm", "fish"));
        GROUPS.put("Trứng", List.of("trứng", "egg", "eggs"));
        GROUPS.put("Sữa", List.of("sữa", "phô mai", "lactose", "milk", "dairy", "cheese"));
        GROUPS.put("Đậu nành", List.of("đậu nành", "đậu hũ", "đậu phụ", "soy", "tofu"));
        GROUPS.put("Đậu phộng", List.of("đậu phộng", "lạc", "peanut", "peanuts"));
        GROUPS.put("Gluten", List.of("gluten", "lúa mì", "bột mì", "bánh mì", "mì", "bia", "wheat"));
    }
    private static final Set<String> SEAFOOD_GROUPS = Set.of("Giáp xác", "Nhuyễn thể", "Cá");

    private AllergyGuard() {}

    /** Các nhóm khách báo dị ứng trong một tin nhắn, kể cả khi gõ không dấu; rỗng nếu tin nhắn không nói về dị ứng. */
    static Set<String> detect(String message) {
        String text = normalize(message);
        // Chỉ bỏ dấu khi khách gõ hoàn toàn không dấu, để "cà phê" không bị hiểu thành "cá"
        boolean plain = text.equals(stripAccents(text));
        Set<String> found = new LinkedHashSet<>();
        if (!containsAny(text, TRIGGERS, plain)) return found;
        GROUPS.forEach((group, words) -> {
            if (containsAny(text, words, plain)) found.add(group);
        });
        if (containsAny(text, List.of(SEAFOOD, "seafood"), plain)) found.addAll(SEAFOOD_GROUPS);
        return found;
    }

    /** Các nhóm mà món xung đột với khách, rỗng nếu không thấy dấu hiệu nào. */
    static Set<String> conflicts(MenuItem item, Set<String> allergies) {
        if (allergies.isEmpty()) return Set.of();
        String text = normalize(Stream.of(item.getName(), item.getIngredients(), item.getAllergens(), item.getDescription())
                .filter(value -> value != null).collect(Collectors.joining(" . ")));
        boolean seafood = containsAny(text, List.of(SEAFOOD), false);
        return allergies.stream()
                .filter(group -> containsAny(text, GROUPS.getOrDefault(group, List.of()), false)
                        || (seafood && SEAFOOD_GROUPS.contains(group)))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static boolean containsAny(String text, List<String> words, boolean plain) {
        return words.stream().map(AllergyGuard::normalize).map(word -> plain ? stripAccents(word) : word)
                .anyMatch(word -> Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(word) + "(?![\\p{L}\\p{N}])").matcher(text).find());
    }

    private static String normalize(String value) { return Normalizer.normalize(value, Normalizer.Form.NFC).toLowerCase(); }

    private static String stripAccents(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('đ', 'd');
    }
}
