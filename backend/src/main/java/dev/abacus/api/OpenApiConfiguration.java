package dev.abacus.api;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Interactive API docs at /swagger-ui.html, with an Authorize button for the access token. */
@Configuration(proxyBeanMethods = false)
class OpenApiConfiguration {

    static final String BEARER = "bearer";

    @Bean
    OpenAPI abacusApi() {
        return new OpenAPI()
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("The accessToken from sign-up or sign-in")))
                .info(new Info().title("Abacus API").version("0.4.0").description("""
                                A digital wallet on a double-entry ledger. Sign up or sign in, then press \
                                Authorize and paste the accessToken. Amounts are strings with two decimals. \
                                Requests that move money need an Idempotency-Key header: a retry with the same \
                                key returns the original result with Idempotent-Replayed: true."""));
    }
}
