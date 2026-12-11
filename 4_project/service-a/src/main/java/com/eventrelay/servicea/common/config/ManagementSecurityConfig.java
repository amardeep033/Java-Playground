package com.eventrelay.servicea.common.config;

import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** Read-only endpoints on the separate loopback management listener. */
@Configuration
public class ManagementSecurityConfig {
    @Bean
    @Order(0)
    SecurityFilterChain managementSecurity(HttpSecurity http) throws Exception {
        return http.securityMatcher(EndpointRequest.to("prometheus", "health"))
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
    }
}
