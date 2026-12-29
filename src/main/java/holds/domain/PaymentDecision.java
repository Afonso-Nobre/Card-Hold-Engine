package holds.domain;

public record PaymentDecision(boolean answer, Account account, Payment payment) {
}
