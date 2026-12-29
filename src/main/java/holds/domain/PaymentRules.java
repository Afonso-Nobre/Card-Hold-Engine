package holds.domain;

public class PaymentRules {

    public static PaymentDecision acceptHold(Account account, Payment payment, Message repeat, long amountCents) {

        if (account == null) return new  PaymentDecision(false, null, null);
        long totalCents = account.totalCents();
        long availableCents = account.availableCents();

        if (repeat != null) return new PaymentDecision(repeat.answer(), null, null);

        if (payment != null) {
            PaymentState paymentState = payment.state();
            boolean answer = (paymentState == PaymentState.COMPLETED);
            return new PaymentDecision(answer, null,  null);
        }

        if (availableCents >= amountCents) {
            Account updatedAccount = new Account(totalCents, availableCents - amountCents);
            Payment newPayment = new Payment(PaymentState.HOLD, amountCents);
            return new PaymentDecision(true, updatedAccount, newPayment);
        } else {
            return new PaymentDecision(false, null, null);
        }
    }
}
