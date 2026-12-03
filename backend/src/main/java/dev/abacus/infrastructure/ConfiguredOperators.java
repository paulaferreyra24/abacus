package dev.abacus.infrastructure;

import dev.abacus.application.Operators;
import dev.abacus.domain.Email;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Operators are the emails listed in {@code abacus.operators}, comma separated (ADR-0008). */
@Component
class ConfiguredOperators implements Operators {

    private final Set<Email> emails;

    ConfiguredOperators(@Value("${abacus.operators:}") String list) {
        this.emails = Arrays.stream(list.split(","))
                .map(String::strip)
                .filter(email -> !email.isEmpty())
                .map(Email::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean isOperator(Email email) {
        return emails.contains(email);
    }
}
