package dev.abacus;

import org.springframework.boot.SpringApplication;

/** Runs the app against a throwaway PostgreSQL container: {@code ./mvnw spring-boot:test-run}. */
public class TestAbacusApplication {

    public static void main(String[] args) {
        SpringApplication.from(AbacusApplication::main)
                .with(TestcontainersConfiguration.class)
                .run(args);
    }
}
