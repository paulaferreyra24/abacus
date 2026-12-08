package dev.abacus;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

/**
 * The whole application on a random port against one PostgreSQL container. Every integration
 * test uses this same setup, so Spring starts the context (and the container) only once.
 *
 * <p>The ledger cannot be truncated (R6), so tests never clean up: each one opens fresh wallets,
 * and after any of them the books must still balance. The one exception is
 * {@link dev.abacus.infrastructure.LedgerSchemaIT}, which writes invalid rows on purpose and so has a
 * database of its own.
 * The nightly reconciliation is off, so it cannot run in the middle of a test.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"abacus.operators=" + IntegrationTest.OPERATOR, "abacus.reconciliation.cron=-"})
@Import(TestcontainersConfiguration.class)
public @interface IntegrationTest {

    /** The one email with the operator role in tests (ADR-0008). */
    String OPERATOR = "operator@abacus.test";
}
