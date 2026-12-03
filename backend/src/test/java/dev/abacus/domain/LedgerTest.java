package dev.abacus.domain;

import static dev.abacus.domain.Fixtures.NOW;
import static dev.abacus.domain.Fixtures.ars;
import static dev.abacus.domain.Fixtures.funding;
import static dev.abacus.domain.Fixtures.transactionId;
import static dev.abacus.domain.Fixtures.wallet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LedgerTest {

    @Nested
    class TopUp {

        @Test
        void moves_money_from_external_funding_into_the_wallet_in_one_transaction() {
            var funding = funding();
            var wallet = wallet("10.00");

            var posting = Ledger.topUp(transactionId(), funding, wallet, ars("250.00"), NOW);

            assertThat(posting.transaction().kind()).isEqualTo(TransactionKind.TOP_UP);
            assertThat(posting.transaction().amountFor(funding.id())).contains(ars("-250.00"));
            assertThat(posting.transaction().amountFor(wallet.id())).contains(ars("250.00"));
            assertThat(posting.account(wallet.id()).balance()).isEqualTo(ars("260.00"));
            assertThat(posting.account(funding.id()).balance()).isEqualTo(ars("-250.00"));
            assertThat(posting.transaction().postedAt()).isEqualTo(NOW);
            assertThat(posting.transaction().description()).isEqualTo("Top-up");
        }

        @Test
        void accepts_exactly_the_limit() {
            var posting = Ledger.topUp(transactionId(), funding(), wallet("0"), ars("1000000.00"), NOW);

            assertThat(posting.accounts()).hasSize(2);
        }

        @Test
        void refuses_one_cent_over_the_limit() {
            assertThatThrownBy(() -> Ledger.topUp(transactionId(), funding(), wallet("0"), ars("1000000.01"), NOW))
                    .isInstanceOf(LimitExceededException.class)
                    .hasMessage("Top-up limit is 1000000.00 ARS, requested 1000000.01 ARS");
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-5.00"})
        void refuses_amounts_that_are_not_positive(String amount) {
            assertThatThrownBy(() -> Ledger.topUp(transactionId(), funding(), wallet("0"), ars(amount), NOW))
                    .isInstanceOf(InvalidAmountException.class);
        }

        @Test
        void only_takes_money_from_a_system_account_into_a_user_account() {
            assertThatThrownBy(() -> Ledger.topUp(transactionId(), wallet("100.00"), wallet("0"), ars("1.00"), NOW))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Ledger.topUp(transactionId(), funding(), funding(), ars("1.00"), NOW))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class Transfer {

        @Test
        void debits_the_sender_and_credits_the_recipient() {
            var ana = wallet("100.00");
            var bruno = wallet("5.00");

            var posting = Ledger.transfer(transactionId(), ana, bruno, ars("40.00"), "  Pizza  ", NOW);

            assertThat(posting.account(ana.id()).balance()).isEqualTo(ars("60.00"));
            assertThat(posting.account(bruno.id()).balance()).isEqualTo(ars("45.00"));
            assertThat(posting.transaction().kind()).isEqualTo(TransactionKind.TRANSFER);
            assertThat(posting.transaction().description()).isEqualTo("Pizza");
        }

        @Test
        void can_empty_the_account_exactly() {
            var ana = wallet("40.00");

            var posting = Ledger.transfer(transactionId(), ana, wallet("0"), ars("40.00"), "", NOW);

            assertThat(posting.account(ana.id()).balance().isZero()).isTrue();
        }

        @Test
        void refuses_when_the_sender_has_less_than_the_amount() {
            assertThatThrownBy(
                            () -> Ledger.transfer(transactionId(), wallet("39.99"), wallet("0"), ars("40.00"), "", NOW))
                    .isInstanceOf(InsufficientFundsException.class)
                    .hasMessage("Insufficient funds: available 39.99 ARS, requested 40.00 ARS");
        }

        @Test
        void refuses_sending_to_the_same_account() {
            var ana = wallet("100.00");

            assertThatThrownBy(() -> Ledger.transfer(transactionId(), ana, ana, ars("1.00"), "", NOW))
                    .isInstanceOf(SameAccountException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-1.00"})
        void refuses_amounts_that_are_not_positive(String amount) {
            assertThatThrownBy(
                            () -> Ledger.transfer(transactionId(), wallet("100.00"), wallet("0"), ars(amount), "", NOW))
                    .isInstanceOf(InvalidAmountException.class);
        }

        @Test
        void refuses_an_amount_in_another_currency() {
            var dollars = Money.of(100, Currency.USD);

            assertThatThrownBy(() -> Ledger.transfer(transactionId(), wallet("100.00"), wallet("0"), dollars, "", NOW))
                    .isInstanceOf(CurrencyMismatchException.class);
        }

        @Test
        void refuses_moving_money_out_of_a_system_account() {
            assertThatThrownBy(() -> Ledger.transfer(transactionId(), funding(), wallet("0"), ars("1.00"), "", NOW))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void accepts_a_description_of_exactly_the_maximum_length() {
            var description = "x".repeat(Limits.MAX_DESCRIPTION_LENGTH);

            var posting = Ledger.transfer(transactionId(), wallet("1.00"), wallet("0"), ars("1.00"), description, NOW);

            assertThat(posting.transaction().description()).hasSize(Limits.MAX_DESCRIPTION_LENGTH);
        }

        @Test
        void refuses_a_description_one_character_too_long() {
            var description = "x".repeat(Limits.MAX_DESCRIPTION_LENGTH + 1);

            assertThatThrownBy(() -> Ledger.transfer(
                            transactionId(), wallet("1.00"), wallet("0"), ars("1.00"), description, NOW))
                    .isInstanceOf(InvalidDescriptionException.class);
        }

        @Test
        void refuses_line_breaks_and_control_characters_in_the_description() {
            assertThatThrownBy(() ->
                            Ledger.transfer(transactionId(), wallet("1.00"), wallet("0"), ars("1.00"), "a\nb", NOW))
                    .isInstanceOf(InvalidDescriptionException.class);
        }

        @Test
        void a_refused_transfer_changes_nothing() {
            var ana = wallet("10.00");
            var bruno = wallet("0");

            assertThatThrownBy(() -> Ledger.transfer(transactionId(), ana, bruno, ars("20.00"), "", NOW))
                    .isInstanceOf(InsufficientFundsException.class);

            assertThat(ana.balance()).isEqualTo(ars("10.00"));
            assertThat(bruno.balance()).isEqualTo(ars("0"));
        }
    }

    @Test
    void every_refusal_has_a_stable_code_for_the_api() {
        DomainException[] all = {
            new InvalidAmountException("x"),
            new CurrencyMismatchException(Currency.ARS, Currency.USD),
            new InsufficientFundsException(Fixtures.accountId(), ars("0"), ars("1.00")),
            new SameAccountException(),
            new LimitExceededException("Top-up", ars("1.00"), ars("2.00")),
            new InvalidDescriptionException("x"),
            new InvalidAliasException("x"),
            new InvalidEmailException("x"),
            new WeakPasswordException("x"),
            new InvalidNameException("x"),
        };

        for (var e : all) {
            String expected = switch (e) {
                case InvalidAmountException _ -> "invalid-amount";
                case CurrencyMismatchException _ -> "currency-mismatch";
                case InsufficientFundsException _ -> "insufficient-funds";
                case SameAccountException _ -> "same-account";
                case LimitExceededException _ -> "limit-exceeded";
                case InvalidDescriptionException _ -> "invalid-description";
                case InvalidAliasException _ -> "invalid-alias";
                case InvalidEmailException _ -> "invalid-email";
                case WeakPasswordException _ -> "weak-password";
                case InvalidNameException _ -> "invalid-name";
            };
            assertThat(e.code()).isEqualTo(expected);
        }
    }
}
