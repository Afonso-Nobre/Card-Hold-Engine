package holds.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CancelRulesTest {

    @Test
    public void cancelWithHold() {
        Account account = new Account(25000, 15000);
        Payment payment = new Payment(PaymentState.HOLD, 10000);

        PaymentDecision decision = PaymentRules.decideCancel(account, payment);

        assertTrue(decision.answer());
        assertEquals(new Account(25000, 25000), decision.account());
        assertEquals(new Payment(PaymentState.CANCELLED, 10000), decision.payment());
    }

    @Test
    public void cancelWithCancelled() {
        Account account = new Account(25000, 15000);
        Payment payment = new Payment(PaymentState.CANCELLED, 10000);

        PaymentDecision decision = PaymentRules.decideCancel(account, payment);

        assertTrue(decision.answer());
        assertNull(decision.account());
        assertNull(decision.payment());
    }

    @Test
    public void cancelWithCompleted() {
        Account account = new Account(25000, 15000);
        Payment payment = new Payment(PaymentState.COMPLETED, 10000);

        PaymentDecision decision = PaymentRules.decideCancel(account, payment);

        assertFalse(decision.answer());
        assertNull(decision.account());
        assertNull(decision.payment());
    }
}
