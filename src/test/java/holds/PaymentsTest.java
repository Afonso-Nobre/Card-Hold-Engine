package holds;

import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.*;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
public class PaymentsTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Test
    void holdTest() throws SQLException {
        Database database = new Database(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        database.migrate();
        Connection conn = database.connect();

        String addAccountQuery = "INSERT INTO accounts (accountID, totalCents, availableCents) VALUES (1, 25000, 25000)";
        PreparedStatement addAccountStmt = conn.prepareStatement(addAccountQuery);
        addAccountStmt.execute();

        Payments p = new Payments(database);

        assertTrue(p.hold(1, 7, 1, 20000, Timestamp.valueOf(LocalDateTime.now())));
        String paymentQuery = "SELECT * FROM payments WHERE paymentID = 7";
        PreparedStatement paymentStmt = conn.prepareStatement(paymentQuery);
        ResultSet paymentRs = paymentStmt.executeQuery();
        assertTrue(paymentRs.next());
        assertEquals(20000, paymentRs.getInt("paymentCents"));
        String accountQuery = "SELECT * FROM accounts WHERE accountID = 1";
        PreparedStatement accountStmt = conn.prepareStatement(accountQuery);
        ResultSet accountRs = accountStmt.executeQuery();
        assertTrue(accountRs.next());
        assertEquals(25000, accountRs.getInt("totalCents"));
        assertEquals(5000, accountRs.getInt("availableCents"));

        assertFalse(p.hold(2, 8, 1, 10000, Timestamp.valueOf(LocalDateTime.now())));
        String paymentQuery2 = "SELECT * FROM payments WHERE paymentID = 8";
        PreparedStatement paymentStmt2 = conn.prepareStatement(paymentQuery2);
        ResultSet paymentRs2 = paymentStmt2.executeQuery();
        assertFalse(paymentRs2.next());
        String accountQuery2 = "SELECT * FROM accounts WHERE accountID = 1";
        PreparedStatement accountStmt2 = conn.prepareStatement(accountQuery2);
        ResultSet accountRs2 = accountStmt2.executeQuery();
        assertTrue(accountRs2.next());
        assertEquals(25000, accountRs2.getInt("totalCents"));
        assertEquals(5000, accountRs2.getInt("availableCents"));
    }
}
