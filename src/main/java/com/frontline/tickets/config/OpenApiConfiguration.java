package com.frontline.tickets.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Names and describes the API in its OpenAPI description, shown at the top of Swagger UI. */
@Configuration
public class OpenApiConfiguration {

    @Bean
    public OpenAPI frontlineTicketsApi() {
        return new OpenAPI().info(new Info()
                .title("Frontline Tickets API")
                .version("1.0")
                .description("Events and their ticket types, issuing tickets safely when a "
                        + "request is retried, and the live sales view. Every error uses the "
                        + "ApiError shape."));
    }
}
