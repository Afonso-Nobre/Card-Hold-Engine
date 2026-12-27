package holds;

import java.sql.*;

public class Payments {

    private Database db;

    public Payments(Database db) {
        this.db = db;
    }

    /**
     * This method handles messages of type hold.
     *
     * @param messageID - the ID of the message
     * @param paymentID - the ID of the payment to which the message is linked
     * @param accountID - the ID of the user's account
     * @param amountCents - the amount in cents to put on hold
     * @param createdAt - moment at which the message is sent and the payment timer starts
     * @return true iff the hold is successful and false otherwise
     * @throws SQLException - in case of a database failure
     */
    public boolean hold(int messageID, int paymentID, int accountID, long amountCents, Timestamp createdAt) throws SQLException {
        try (Connection conn = this.db.connect()) {

            conn.setAutoCommit(false); // use transaction

            String messageQuery = "SELECT * FROM messages WHERE accountID = ? AND messageID = ?";
            PreparedStatement messageStmt = conn.prepareStatement(messageQuery);
            messageStmt.setInt(1, accountID);
            messageStmt.setInt(2, messageID);
            ResultSet messageRs = messageStmt.executeQuery();
            if (messageRs.next()) {
                return messageRs.getBoolean("answer");
            }

            String paymentQuery = "SELECT * FROM payments WHERE accountID = ? AND paymentID = ?";
            PreparedStatement paymentStmt = conn.prepareStatement(paymentQuery);
            paymentStmt.setInt(1, accountID);
            paymentStmt.setInt(2, paymentID);
            ResultSet paymentRs = paymentStmt.executeQuery();
            if (paymentRs.next()) {
                PaymentState paymentState = PaymentState.valueOf(paymentRs.getString("state").toUpperCase());
                return paymentState == PaymentState.COMPLETED;
            }

            String accountQuery = "SELECT * FROM accounts WHERE accountID = ?";
            PreparedStatement accountStmt = conn.prepareStatement(accountQuery);
            accountStmt.setInt(1, accountID);
            ResultSet accountRs = accountStmt.executeQuery();
            if (!accountRs.next()) {
                System.out.println("Account does not exist");
                return false;
            }
            long totalCents = accountRs.getLong("totalCents");
            long availableCents = accountRs.getLong("availableCents");

            if (availableCents >= amountCents) {
                String addMessageQuery = "INSERT INTO messages VALUES (?, ?, ?, ?::MessageType, ?, ?, ?)";
                PreparedStatement addMessageStmt = conn.prepareStatement(addMessageQuery);
                addMessageStmt.setInt(1, accountID);
                addMessageStmt.setInt(2, paymentID);
                addMessageStmt.setInt(3, messageID);
                addMessageStmt.setString(4, MessageType.HOLD.toString());
                addMessageStmt.setTimestamp(5, createdAt);
                addMessageStmt.setLong(6, amountCents);
                addMessageStmt.setBoolean(7, true);
                addMessageStmt.executeUpdate();

                String addPaymentQuery = "INSERT INTO payments VALUES (?, ?, ?::PaymentState, ?, ?)";
                PreparedStatement addPaymentStmt = conn.prepareStatement(addPaymentQuery);
                addPaymentStmt.setInt(1, accountID);
                addPaymentStmt.setInt(2, paymentID);
                addPaymentStmt.setString(3, PaymentState.HOLD.toString());
                addPaymentStmt.setTimestamp(4, createdAt);
                addPaymentStmt.setLong(5, amountCents);
                addPaymentStmt.executeUpdate();

                String updateAccountQuery = "UPDATE accounts SET totalCents = ?, availableCents = ? WHERE accountID = ?";
                PreparedStatement updateAccountStmt = conn.prepareStatement(updateAccountQuery);
                updateAccountStmt.setLong(1, totalCents);
                updateAccountStmt.setLong(2, availableCents - amountCents);
                updateAccountStmt.setInt(3, accountID);
                updateAccountStmt.executeUpdate();

                conn.commit(); // commit transaction

                return true;
            } else {
                String addMessageQuery = "INSERT INTO messages VALUES (?, ?, ?, ?::MessageType, ?, ?, ?)";
                PreparedStatement addMessageStmt = conn.prepareStatement(addMessageQuery);
                addMessageStmt.setInt(1, accountID);
                addMessageStmt.setInt(2, paymentID);
                addMessageStmt.setInt(3, messageID);
                addMessageStmt.setString(4, MessageType.HOLD.toString());
                addMessageStmt.setTimestamp(5, createdAt);
                addMessageStmt.setLong(6, amountCents);
                addMessageStmt.setBoolean(7, false);
                addMessageStmt.executeUpdate();

                conn.commit();

                return false;
            }
        }
    }
}
