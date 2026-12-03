package dev.abacus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Composition root: Spring wires the adapters in {@code infrastructure} and {@code api} to the use cases. */
@SpringBootApplication
public class AbacusApplication {

    public static void main(String[] args) {
        SpringApplication.run(AbacusApplication.class, args);
    }
}
