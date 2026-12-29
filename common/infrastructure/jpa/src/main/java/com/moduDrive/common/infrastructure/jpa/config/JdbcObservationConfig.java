package com.moduDrive.common.infrastructure.jpa.config;

import io.micrometer.observation.ObservationPredicate;
import io.micrometer.observation.ObservationRegistry;
import net.ttddyy.observation.tracing.DataSourceBaseContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass(DataSourceBaseContext.class)
public class JdbcObservationConfig {

    /** 이미 시작된 trace 안에서만 span을 만들어 아웃박스 폴링마다 trace가 생기는 것을 막는다 */
    @Bean
    public ObservationPredicate jdbcOnlyWithinTrace(ObjectProvider<ObservationRegistry> registry) {
        return (name, context) -> !(context instanceof DataSourceBaseContext)
                || registry.getObject().getCurrentObservation() != null;
    }
}
