package dev.abacus.domain;

import static dev.abacus.domain.Fixtures.accountId;
import static dev.abacus.domain.Fixtures.ars;
import static dev.abacus.domain.Fixtures.funding;
import static dev.abacus.domain.Fixtures.wallet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AccountTest {

    @Test
    void opens_with_a_zero_balance() {
        var account = Account.open(accountId(), AccountType.USER, Currency.ARS);

        assertThat(account.balance()).isEqualTo(ars("0"));
        assertThat(account.currency()).isEqualTo(Currency.ARS);
    }

    @Test
    void posting_returns_a_new_account_and_leaves_the_original_untouched() {
        var before = wallet("100.00");

        var after = before.post(ars("-30.00"));

        assertThat(after.balance()).isEqualTo(ars("70.00"));
        assertThat(before.balance()).isEqualTo(ars("100.00"));
    }

    @Test
    void a_user_account_can_reach_exactly_zero() {
        assertThat(wallet("50.00").post(ars("-50.00")).balance().isZero()).isTrue();
    }

    @Test
    void a_user_account_never_goes_below_zero() {
        var account = wallet("50.00");

        assertThatThrownBy(() -> account.post(ars("-50.01")))
                .isInstanceOf(InsufficientFundsException.class)
                .hasMessage("Insufficient funds: available 50.00 ARS, requested 50.01 ARS")
                .extracting(e -> ((InsufficientFundsException) e).account())
                .isEqualTo(account.id());
    }

    @Test
    void a_system_account_may_go_negative() {
        assertThat(funding().post(ars("-1000.00")).balance()).isEqualTo(ars("-1000.00"));
    }

    @Test
    void a_user_account_cannot_be_built_with_a_negative_balance() {
        assertThatThrownBy(() -> new Account(accountId(), AccountType.USER, ars("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejects_amounts_in_another_currency() {
        assertThatThrownBy(() -> wallet("10.00").post(Money.of(100, Currency.USD)))
                .isInstanceOf(CurrencyMismatchException.class);
    }
}
