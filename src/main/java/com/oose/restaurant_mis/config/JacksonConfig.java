package com.oose.restaurant_mis.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.oose.restaurant_mis.entity.User;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Entity User được trả ra JSON ở nhiều nơi (nhân viên, order.staff, nhật ký...).
 * Mixin này loại mật khẩu khỏi mọi JSON mà không phải sửa Entity.
 */
@Configuration
public class JacksonConfig {

    private interface HidePassword {
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String getPassword();
    }

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer hideUserPassword() {
        return builder -> builder.mixIn(User.class, HidePassword.class);
    }
}
