package com.moduDrive.common.infrastructure.jpa.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.sql.DataSource;
import java.util.Optional;
import java.util.UUID;

@EnableJpaAuditing(auditorAwareRef = "auditorAware")
@Configuration
@ConditionalOnClass(DataSource.class)
public class AuditingConfig {

    private static final String USER_ID_HEADER = "X_USER_ID";

    /** HTTP 요청 밖이거나 {@code X_USER_ID}가 없거나 형식이 잘못되면 비어 있다 */
    @Bean
    public AuditorAware<UUID> auditorAware() {
        return () -> {
            if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
                return Optional.empty();
            }
            HttpServletRequest request = attrs.getRequest();
            String header = request.getHeader(USER_ID_HEADER);
            if (header == null) {
                return Optional.empty();
            }
            try {
                return Optional.of(UUID.fromString(header));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        };
    }
}
