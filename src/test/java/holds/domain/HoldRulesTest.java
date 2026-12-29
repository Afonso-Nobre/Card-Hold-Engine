package holds.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class HoldRulesTest {

    @Test
    public void holdWithNoPayment() {
        Account account = new Account(25000, 25000);

        PaymentDecision decision = PaymentRules.decideHold(account, null, 10000);

        assertTrue(decision.answer());
        assertEquals(new Account(25000, 15000), decision.account());
        assertEquals(new Payment(PaymentState.HOLD, 10000), decision.payment());
    }

    @Test
    public void holdWithCompletePayment() {
        Account account = new Account(25000, 25000);
        Payment payment = new Payment(PaymentState.COMPLETED, 10000);

        PaymentDecision decision = PaymentRules.decideHold(account, payment, 10000);

        assertTrue(decision.answer());
        assertNull(decision.account());
        assertNull(decision.payment());
    }

    @Test
    public void holdWithOtherPayments() {
        Account account = new Account(25000, 25000);
        PaymentState[] states = new PaymentState[]{PaymentState.HOLD, PaymentState.CANCELLED, PaymentState.EXPIRED, PaymentState.EARLYCANCEL};
        for (PaymentState state : states) {
            Payment payment = new Payment(state, 10000);

            PaymentDecision decision = PaymentRules.decideHold(account, payment, 10000);

            assertFalse(decision.answer());
            assertNull(decision.account());
            assertNull(decision.payment());
        }
    }
}
