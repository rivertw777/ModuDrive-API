package com.moduDrive.gateway.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

@Configuration
class WebClientConfig {

    // 전체 시간은 AuthClient의 TimeLimiter가 제한한다. 유휴 제한은 Service
    // Connect보다 짧아야 끊긴 연결을 재사용하지 않는다.
    @Bean
    WebClient authWebClient(WebClient.Builder builder, @Value("${clients.auth-service.url}") String authServiceUrl) {
        ConnectionProvider pool = ConnectionProvider.builder("auth")
                .maxIdleTime(Duration.ofSeconds(30))
                .evictInBackground(Duration.ofSeconds(10))
                .build();
        return builder.baseUrl(authServiceUrl)
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create(pool)))
                .build();
    }
}
