package com.carrental.config;

import com.carrental.service.AdminProvisioning;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableScheduling
public class BootstrapConfig {
    @Bean ApplicationRunner provision(AdminProvisioning access, AppSettings settings) {
        return args -> access.bootstrap(settings.bootstrapEmail(), settings.bootstrapPassword());
    }
}
