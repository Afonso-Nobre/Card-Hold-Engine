package holds.services;

import holds.domain.*;
import holds.repositories.Database;

import java.sql.*;

import static holds.domain.PaymentRules.*;
import static holds.repositories.PaymentsRepository.*;

/**
 * Applies hold, charge and cancel messages to an account.
 * Each message is handled in one transaction, so the payment, the balances and the stored
 * answer are saved together or not at all. The transaction locks the account row before it reads
 * anything else. Messages for the same account therefore run one after the other, while different
 * accounts can run in parallel.
 * A message ID is unique within an account. Sending the same message again returns the
 * original answer and changes nothing.
 */
public class PaymentsService {

    private Database db;

    public PaymentsService(Database db) {
        this.db = db;
    }

    /**
     * Puts money on hold for a new payment. This lowers the available balance but not the total.
     *
     * @param messageID identifies this message, so that repeats are recognised
     * @param paymentID the payment to create
     * @param accountID the account to hold the money on
     * @param amountCents the amount to hold, in cents
     * @param createdAt when the message was received
     * @return true if the money is on hold, or if the payment was already completed and nothing
     *     changed; false if too little is available, the payment is already on hold or cancelled, or
     *     the account does not exist
     * @throws SQLException if the database fails, in which case nothing is saved
     */
    public boolean hold(int messageID, int paymentID, int accountID, long amountCents, Timestamp createdAt) throws SQLException {
        try (Connection conn = this.db.connect()) {

            conn.setAutoCommit(false); // use transaction

            // findAccount first -> lock
            Account account = findAccount(conn, accountID);

            Message repeat = findMessage(conn, accountID, messageID);
            Payment payment = findPayment(conn, accountID, paymentID);

            PaymentDecision decision = acceptHold(account, payment, repeat, amountCents);

            if (repeat != null) {
                conn.rollback(); // rollback in case of repeat
                return decision.answer();
            }

            Account updatedAccount = decision.account();
            Payment newPayment = decision.payment();

            if (updatedAccount != null) {
                long totalCents = decision.account().totalCents();
                long availableCents = decision.account().availableCents();
                updateAccount(conn, accountID, totalCents, availableCents);
            }

            if (newPayment != null) {
                createPayment(conn, accountID, paymentID, PaymentState.HOLD, createdAt, amountCents);
            }

            boolean successful = decision.answer();
            createMessage(conn, accountID, paymentID, messageID, MessageType.HOLD, createdAt, amountCents, successful);
            conn.commit();
            return successful;
        }
    }

    /**
     * Takes the final amount for a payment. This replaces its hold, if there is one, even when the
     * amounts differ. A charge is accepted even if the balance becomes negative.
     *
     * @param messageID identifies this message, so that repeats are recognised
     * @param paymentID the payment to complete, which does not need a hold
     * @param accountID the account to charge
     * @param amountCents the amount to charge, in cents
     * @param createdAt when the message was received
     * @return true if the account was charged; false if the payment is already completed or
     *     cancelled, or the account does not exist
     * @throws SQLException if the database fails, in which case nothing is saved
     */
    public boolean charge(int messageID, int paymentID, int accountID, long amountCents, Timestamp createdAt) throws SQLException {
        try (Connection conn = this.db.connect()) {

            conn.setAutoCommit(false);

            Account account = findAccount(conn, accountID);
            if (account == null) return false;
            long totalCents = account.totalCents();
            long availableCents = account.availableCents();

            var repeat = findMessage(conn, accountID, messageID);
            if (repeat != null) return repeat.answer();

            Payment payment = findPayment(conn, accountID, paymentID);
            if (payment != null) {
                PaymentState paymentState = payment.state();
                if (paymentState == PaymentState.HOLD) {
                    long holdCents = payment.paymentCents();
                    createMessage(conn, accountID, paymentID, messageID, MessageType.CHARGE, createdAt, amountCents, true);
                    updatePayment(conn, accountID, paymentID, PaymentState.COMPLETED, amountCents);
                    updateAccount(conn, accountID, totalCents - amountCents, availableCents + holdCents - amountCents);
                    conn.commit();
                    return true;
                } else if (paymentState == PaymentState.CANCELLED ||  paymentState == PaymentState.COMPLETED) {
                    createMessage(conn, accountID, paymentID, messageID, MessageType.CHARGE, createdAt, amountCents, false);
                    conn.commit();
                    return false;
                } else {
                    System.out.println("EXPIRED and EARLYCANCELLED not handled yet");
                    conn.commit();
                    return false;
                }
            }

            createMessage(conn, accountID, paymentID, messageID, MessageType.CHARGE, createdAt, amountCents, true);
            createPayment(conn, accountID, paymentID, PaymentState.COMPLETED, createdAt, amountCents);
            updateAccount(conn, accountID, totalCents - amountCents, availableCents - amountCents);

            conn.commit();

            return true;
        }
    }

    /**
     * Cancels a payment on hold and makes its money available again.
     *
     * @param messageID identifies this message, so that repeats are recognised
     * @param paymentID the payment to cancel
     * @param accountID the account the payment belongs to
     * @param createdAt when the message was received
     * @return true if the payment is now cancelled, or already was; false if it is completed or does
     *     not exist, or the account does not exist
     * @throws SQLException if the database fails, in which case nothing is saved
     */
    public boolean cancel(int messageID, int paymentID, int accountID, Timestamp createdAt) throws SQLException {
        try (Connection conn = this.db.connect()) {

            conn.setAutoCommit(false);

            Account account = findAccount(conn, accountID);
            if (account == null) return false;
            long totalCents = account.totalCents();
            long availableCents = account.availableCents();

            var repeat = findMessage(conn, accountID, messageID);
            if (repeat != null) return repeat.answer();

            Payment payment = findPayment(conn, accountID, paymentID);
            if (payment != null) {
                PaymentState paymentState = payment.state();
                if (paymentState == PaymentState.HOLD) {
                    long holdCents = payment.paymentCents();
                    createMessage(conn, accountID, paymentID, messageID, MessageType.CANCEL, createdAt, 0, true);
                    updatePayment(conn, accountID, paymentID, PaymentState.CANCELLED, holdCents);
                    updateAccount(conn, accountID, totalCents, availableCents + holdCents);
                    conn.commit();
                    return true;
                } else if (paymentState == PaymentState.CANCELLED) {
                    createMessage(conn, accountID, paymentID, messageID, MessageType.CANCEL, createdAt, 0, true);
                    conn.commit();
                    return true;
                } else if (paymentState == PaymentState.COMPLETED) {
                    createMessage(conn, accountID, paymentID, messageID, MessageType.CANCEL, createdAt, 0, false);
                    conn.commit();
                    return false;
                } else {
                    System.out.println("EXPIRED and EARLYCANCELLED not handled yet");
                    conn.commit();
                    return false;
                }
            }

            // EARLYCANCEL TO BE IMPLEMENTED
            createMessage(conn, accountID, paymentID, messageID, MessageType.CANCEL, createdAt, 0, false);
            conn.commit();
            return false;
        }
    }
}
