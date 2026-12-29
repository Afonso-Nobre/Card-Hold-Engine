package holds.domain;

public class PaymentRules {

    public static PaymentDecision decideHold(Account account, Payment payment, Message repeat, long amountCents) {

        if (account == null) return new PaymentDecision(false, null, null);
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

    public static PaymentDecision decideCharge(Account account, Payment payment, Message repeat, long amountCents) {

        if (account == null) return new PaymentDecision(false, null, null);
        long totalCents = account.totalCents();
        long availableCents = account.availableCents();

        if (repeat != null) return new PaymentDecision(repeat.answer(), null, null);

        if (payment != null) {
            PaymentState paymentState = payment.state();
            if (paymentState == PaymentState.HOLD) {
                long holdCents = payment.paymentCents();
                Account updatedAccount = new Account(totalCents - amountCents, availableCents + holdCents - amountCents);
                Payment updatedPayment = new Payment(PaymentState.COMPLETED, amountCents);
                return new PaymentDecision(true, updatedAccount, updatedPayment);
            } else if (paymentState == PaymentState.CANCELLED ||  paymentState == PaymentState.COMPLETED) {
                return new PaymentDecision(false, null, null);
            } else {
                System.out.println("EXPIRED and EARLYCANCELLED not handled yet");
                return new PaymentDecision(false, null, null);
            }
        }

        Account updatedAccount = new Account(totalCents - amountCents, availableCents - amountCents);
        Payment newPayment = new Payment(PaymentState.COMPLETED, amountCents);
        return new PaymentDecision(true, updatedAccount, newPayment);
    }

    public static PaymentDecision decideCancel(Account account, Payment payment, Message repeat) {

        if (account == null) return new PaymentDecision(false, null, null);
        long totalCents = account.totalCents();
        long availableCents = account.availableCents();

        if (repeat != null) return new PaymentDecision(repeat.answer(), null, null);

        if (payment != null) {
            PaymentState paymentState = payment.state();
            if (paymentState == PaymentState.HOLD) {
                long holdCents = payment.paymentCents();
                Account updatedAccount = new Account(totalCents, availableCents + holdCents);
                Payment updatedPayment = new Payment(PaymentState.CANCELLED, holdCents);
                return new PaymentDecision(true, updatedAccount, updatedPayment);
            } else if (paymentState == PaymentState.CANCELLED) {
                return new PaymentDecision(true, null, null);
            } else if (paymentState == PaymentState.COMPLETED) {
                return new PaymentDecision(false, null, null);
            } else {
                System.out.println("EXPIRED and EARLYCANCELLED not handled yet");
                return new PaymentDecision(false, null, null);
            }
        }

        // EARLYCANCEL TO BE IMPLEMENTED
        return new PaymentDecision(false, null, null);
    }
}
