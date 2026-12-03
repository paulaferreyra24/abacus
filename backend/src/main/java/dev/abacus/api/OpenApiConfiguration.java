package dev.abacus.api;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Interactive API docs at /swagger-ui.html. */
@Configuration(proxyBeanMethods = false)
class OpenApiConfiguration {

    @Bean
    OpenAPI abacusApi() {
        return new OpenAPI()
                .info(new Info().title("Abacus API").version("0.2.0").description("""
                                A digital wallet on a double-entry ledger. Amounts are strings with two \
                                decimals. Requests that move money need an Idempotency-Key header: a retry \
                                with the same key returns the original result with Idempotent-Replayed: true."""));
    }
}
