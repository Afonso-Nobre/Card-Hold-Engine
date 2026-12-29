package holds.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ChargeRulesTest {

    @Test
    public void chargeWithNoPayment() {
        Account account = new Account(25000, 25000);

        PaymentDecision decision = PaymentRules.decideCharge(account, null, 10000);

        assertTrue(decision.answer());
        assertEquals(new Account(15000, 15000), decision.account());
        assertEquals(new Payment(PaymentState.COMPLETED, 10000), decision.payment());
    }

    @Test
    public void chargeWithHold() {
        Account account = new Account(25000, 15000);
        Payment payment = new Payment(PaymentState.HOLD, 10000);

        PaymentDecision decision = PaymentRules.decideCharge(account, payment, 10000);

        assertTrue(decision.answer());
        assertEquals(new Account(15000, 15000), decision.account());
        assertEquals(new Payment(PaymentState.COMPLETED, 10000), decision.payment());
    }

    @Test
    public void chargeWithCompletedOrCancelled() {
        Account account = new Account(25000, 25000);
        PaymentState[] states = new PaymentState[]{PaymentState.COMPLETED, PaymentState.CANCELLED};
        for (PaymentState state : states) {
            Payment payment = new Payment(state, 10000);

            PaymentDecision decision = PaymentRules.decideCharge(account, payment, 10000);

            assertFalse(decision.answer());
            assertNull(decision.account());
            assertNull(decision.payment());
        }
    }
}
