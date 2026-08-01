package com.ledgercfo.musicinsights.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI musicInsightsOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Music Catalog Insights API")
                        .version("1.0.0")
                        .description("""
                                Search the public iTunes catalog, save albums into a personal
                                library, view analytics, and query the library in natural
                                language.

                                All endpoints except /api/auth/register and /api/auth/login
                                require an `Authorization: Bearer <jwt>` header.
                                """))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
