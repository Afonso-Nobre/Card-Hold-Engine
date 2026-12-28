package holds;

import java.sql.*;
import java.util.Optional;

/**
 * Applies hold, charge and cancel messages to an account.
 * Each message is handled in one transaction, so the payment, the balances and the stored
 * answer are saved together or not at all. The transaction locks the account row before it reads
 * anything else. Messages for the same account therefore run one after the other, while different
 * accounts can run in parallel.
 * A message ID is unique within an account. Sending the same message again returns the
 * original answer and changes nothing.
 */
public class Payments {

    private Database db;

    public Payments(Database db) {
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
            if (account == null) return false;
            long totalCents = account.totalCents();
            long availableCents = account.availableCents();

            var repeat = findMessage(conn, accountID, messageID);
            if (repeat.isPresent()) return repeat.get();

            Payment payment = findPayment(conn, accountID, paymentID);
            if (payment != null) {
                PaymentState paymentState = payment.state();
                boolean answer = (paymentState == PaymentState.COMPLETED);
                createMessage(conn, accountID, paymentID, messageID, MessageType.HOLD, createdAt, amountCents, answer);
                conn.commit();
                return answer;
            }

            if (availableCents >= amountCents) {
                createMessage(conn, accountID, paymentID, messageID, MessageType.HOLD, createdAt, amountCents, true);
                createPayment(conn, accountID, paymentID, PaymentState.HOLD, createdAt, amountCents);
                updateAccount(conn, accountID, totalCents, availableCents - amountCents);

                conn.commit(); // commit transaction

                return true;
            } else {
                createMessage(conn, accountID, paymentID, messageID, MessageType.HOLD, createdAt, amountCents, false);

                conn.commit();

                return false;
            }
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
            if (repeat.isPresent()) return repeat.get();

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
            if (repeat.isPresent()) return repeat.get();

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

    private Account findAccount(Connection conn, int accountID) throws SQLException {
        String findAccountQuery = "SELECT * FROM accounts WHERE accountID = ? FOR UPDATE"; // blocked by a lock
        PreparedStatement findAccountStmt = conn.prepareStatement(findAccountQuery);
        findAccountStmt.setInt(1, accountID);
        ResultSet accountRs = findAccountStmt.executeQuery();
        if (!accountRs.next()) {
            System.out.println("Account does not exist");
            return null;
        }
        long totalCents = accountRs.getLong("totalCents");
        long availableCents = accountRs.getLong("availableCents");
        return new Account(totalCents, availableCents);
    }

    private Payment findPayment(Connection conn, int accountID, int paymentID) throws SQLException {
        String paymentQuery = "SELECT * FROM payments WHERE accountID = ? AND paymentID = ?";
        PreparedStatement paymentStmt = conn.prepareStatement(paymentQuery);
        paymentStmt.setInt(1, accountID);
        paymentStmt.setInt(2, paymentID);
        ResultSet paymentRs = paymentStmt.executeQuery();
        if (!paymentRs.next()) {
            return null;
        }
        PaymentState paymentState = PaymentState.valueOf(paymentRs.getString("state").toUpperCase());
        long paymentCents = paymentRs.getLong("paymentCents");
        return new Payment(paymentState, paymentCents);
    }

    private Optional<Boolean> findMessage(Connection conn, int accountID, int messageID) throws SQLException {
        String messageQuery = "SELECT * FROM messages WHERE accountID = ? AND messageID = ?";
        PreparedStatement messageStmt = conn.prepareStatement(messageQuery);
        messageStmt.setInt(1, accountID);
        messageStmt.setInt(2, messageID);
        ResultSet messageRs = messageStmt.executeQuery();
        if (messageRs.next()) {
            return Optional.of(messageRs.getBoolean("answer"));
        } else {
            return Optional.empty();
        }
    }

    private void createMessage(Connection conn, int accountID, int paymentID, int messageID, MessageType type, Timestamp createdAt, long messageCents, boolean successful) throws SQLException {
        String createMessageQuery = "INSERT INTO messages VALUES (?, ?, ?, ?::MessageType, ?, ?, ?)";
        PreparedStatement createMessageStmt = conn.prepareStatement(createMessageQuery);
        createMessageStmt.setInt(1, accountID);
        createMessageStmt.setInt(2, paymentID);
        createMessageStmt.setInt(3, messageID);
        createMessageStmt.setString(4, type.toString());
        createMessageStmt.setTimestamp(5, createdAt);
        createMessageStmt.setLong(6, messageCents);
        createMessageStmt.setBoolean(7, successful);
        createMessageStmt.executeUpdate();
    }

    private void createPayment(Connection conn, int accountID, int paymentID, PaymentState state, Timestamp createdAt, long paymentCents) throws SQLException {
        String createPaymentQuery = "INSERT INTO payments VALUES (?, ?, ?::PaymentState, ?, ?)";
        PreparedStatement createPaymentStmt = conn.prepareStatement(createPaymentQuery);
        createPaymentStmt.setInt(1, accountID);
        createPaymentStmt.setInt(2, paymentID);
        createPaymentStmt.setString(3, state.toString());
        createPaymentStmt.setTimestamp(4, createdAt);
        createPaymentStmt.setLong(5, paymentCents);
        createPaymentStmt.executeUpdate();
    }

    private void updatePayment(Connection conn, int accountID, int paymentID, PaymentState state, long paymentCents) throws SQLException {
        String createPaymentQuery = "UPDATE payments SET state = ?::PaymentState, paymentCents = ? WHERE accountID = ? AND paymentID = ?";
        PreparedStatement createPaymentStmt = conn.prepareStatement(createPaymentQuery);
        createPaymentStmt.setString(1, state.toString());
        createPaymentStmt.setLong(2, paymentCents);
        createPaymentStmt.setInt(3, accountID);
        createPaymentStmt.setInt(4, paymentID);
        createPaymentStmt.executeUpdate();
    }
    
    private void updateAccount(Connection conn, int accountID, long totalCents, long availableCents) throws SQLException {
        String updateAccountQuery = "UPDATE accounts SET totalCents = ?, availableCents = ? WHERE accountID = ?";
        PreparedStatement updateAccountStmt = conn.prepareStatement(updateAccountQuery);
        updateAccountStmt.setLong(1, totalCents);
        updateAccountStmt.setLong(2, availableCents);
        updateAccountStmt.setInt(3, accountID);
        updateAccountStmt.executeUpdate();
    }
}
