package holds.repositories;

import holds.domain.*;

import java.sql.*;
import java.util.Optional;

public class PaymentsRepository {

    public static Account findAccount(Connection conn, int accountID) throws SQLException {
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

    public static Payment findPayment(Connection conn, int accountID, int paymentID) throws SQLException {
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

    public static Message findMessage(Connection conn, int accountID, int messageID) throws SQLException {
        String messageQuery = "SELECT * FROM messages WHERE accountID = ? AND messageID = ?";
        PreparedStatement messageStmt = conn.prepareStatement(messageQuery);
        messageStmt.setInt(1, accountID);
        messageStmt.setInt(2, messageID);
        ResultSet messageRs = messageStmt.executeQuery();
        if (!messageRs.next()) {
            return null;
        }
        MessageType messageType = MessageType.valueOf(messageRs.getString("type").toUpperCase());
        long messageCents = messageRs.getLong("messageCents");
        boolean answer = messageRs.getBoolean("answer");
        return new Message(messageType, messageCents, answer);
    }

    public static void createMessage(Connection conn, int accountID, int paymentID, int messageID, MessageType type, Timestamp createdAt, long messageCents, boolean successful) throws SQLException {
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

    public static void createPayment(Connection conn, int accountID, int paymentID, PaymentState state, Timestamp createdAt, long paymentCents) throws SQLException {
        String createPaymentQuery = "INSERT INTO payments VALUES (?, ?, ?::PaymentState, ?, ?)";
        PreparedStatement createPaymentStmt = conn.prepareStatement(createPaymentQuery);
        createPaymentStmt.setInt(1, accountID);
        createPaymentStmt.setInt(2, paymentID);
        createPaymentStmt.setString(3, state.toString());
        createPaymentStmt.setTimestamp(4, createdAt);
        createPaymentStmt.setLong(5, paymentCents);
        createPaymentStmt.executeUpdate();
    }

    public static void updatePayment(Connection conn, int accountID, int paymentID, PaymentState state, long paymentCents) throws SQLException {
        String createPaymentQuery = "UPDATE payments SET state = ?::PaymentState, paymentCents = ? WHERE accountID = ? AND paymentID = ?";
        PreparedStatement createPaymentStmt = conn.prepareStatement(createPaymentQuery);
        createPaymentStmt.setString(1, state.toString());
        createPaymentStmt.setLong(2, paymentCents);
        createPaymentStmt.setInt(3, accountID);
        createPaymentStmt.setInt(4, paymentID);
        createPaymentStmt.executeUpdate();
    }

    public static void updateAccount(Connection conn, int accountID, long totalCents, long availableCents) throws SQLException {
        String updateAccountQuery = "UPDATE accounts SET totalCents = ?, availableCents = ? WHERE accountID = ?";
        PreparedStatement updateAccountStmt = conn.prepareStatement(updateAccountQuery);
        updateAccountStmt.setLong(1, totalCents);
        updateAccountStmt.setLong(2, availableCents);
        updateAccountStmt.setInt(3, accountID);
        updateAccountStmt.executeUpdate();
    }
}
