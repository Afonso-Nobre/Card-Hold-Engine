package holds.domain;

/**
 * Decides what each message does to an account and its payment.
 * These methods only calculate. They don't read or save anything, so every rule can be tested
 * without a database.
 */
public class PaymentRules {

    /**
     * Accepts a hold on a new payment if enough money is available. A hold that arrives after its
     * payment was completed is accepted, but changes nothing.
     *
     * @param account the user's account
     * @param payment the existing payment, or null if there is none
     * @param amountCents the amount involved in this payment
     * @return whether the hold is accepted, along with the updated account and payment
     */
    public static PaymentDecision decideHold(Account account, Payment payment, long amountCents) {

        long totalCents = account.totalCents();
        long availableCents = account.availableCents();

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

    /**
     * Accepts a charge on a new payment or one on hold, even if the balance becomes negative.
     *
     * @param account the user's account
     * @param payment the existing payment, or null if there is none
     * @param amountCents the amount involved in this payment
     * @return whether the hold is accepted, along with the updated account and payment
     */
    public static PaymentDecision decideCharge(Account account, Payment payment, long amountCents) {

        long totalCents = account.totalCents();
        long availableCents = account.availableCents();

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

    /**
     * Cancels a payment on hold and releases its money. Cancelling twice is accepted, but changes
     * nothing.
     *
     * @param account the user's account
     * @param payment the existing payment, or null if there is none
     * @return whether the hold is accepted, along with the updated account and payment
     */
    public static PaymentDecision decideCancel(Account account, Payment payment) {

        long totalCents = account.totalCents();
        long availableCents = account.availableCents();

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
