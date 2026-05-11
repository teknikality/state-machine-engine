package com.example.statemachine.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI stateMachineOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("State Machine Engine API")
                        .description("""
                                A state machine engine that models pipelines as stages connected by transition rules,
                                and tracks leads as they move through those stages.

                                Key features:
                                - Pipeline definition with stages and transition rules (with optional enforced conditions)
                                - Lead lifecycle management with full transition history
                                - Hybrid idempotency: client-supplied Idempotency-Key header + automatic same-stage no-op
                                - Snapshot-based concurrency: all domain types are immutable records
                                """)
                        .version("0.0.1")
                        .license(new License().name("MIT")));
    }
}
