package com.moduDrive.common.infrastructure.observability;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

/** gateway(WebFlux)는 {@code X_USER_ID}를 읽지 않고 설정하는 쪽이라 제외한다 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ObservabilityAutoConfiguration {

    /** 태그를 붙일 span이 먼저 열려 있어야 하므로 ServerHttpObservationFilter 바로 뒤에 둔다 */
    @Bean
    FilterRegistrationBean<UserIdObservationFilter> userIdObservationFilter() {
        FilterRegistrationBean<UserIdObservationFilter> registration =
                new FilterRegistrationBean<>(new UserIdObservationFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        return registration;
    }
}
