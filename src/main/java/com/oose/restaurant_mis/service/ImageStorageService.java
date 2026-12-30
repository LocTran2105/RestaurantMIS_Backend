package com.oose.restaurant_mis.service;

import com.cloudinary.Cloudinary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@Service
public class ImageStorageService {
    private static final Logger log = LoggerFactory.getLogger(ImageStorageService.class);
    private static final String FOLDER = "foodie/menu-items";

    private final Cloudinary cloudinary;

    public ImageStorageService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    /** Tải ảnh lên Cloudinary và trả về địa chỉ https của ảnh. File không phải ảnh sẽ bị Cloudinary từ chối. */
    public String upload(MultipartFile image) {
        String type = image.getContentType();
        if (type == null || !type.startsWith("image/")) {
            throw new ImageUploadException("Vui lòng chọn một file ảnh!", null);
        }
        if (cloudinary.config.cloudName.isBlank() || cloudinary.config.apiKey.isBlank() || cloudinary.config.apiSecret.isBlank()) {
            throw new ImageUploadException("Chưa cấu hình Cloudinary nên không thể tải ảnh lên!", null);
        }
        try {
            Map<?, ?> result = cloudinary.uploader().upload(image.getBytes(),
                    Map.of("folder", FOLDER, "resource_type", "image"));
            return (String) result.get("secure_url");
        } catch (Exception e) {
            log.error("Tải ảnh lên Cloudinary thất bại: {}", e.getMessage());
            throw new ImageUploadException("Không tải được ảnh lên Cloudinary! Vui lòng kiểm tra file ảnh hoặc thử lại sau.", e);
        }
    }
}
