package holds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

import holds.repositories.Database;
import holds.services.PaymentsService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Each test uses its own account, because they share one database. */
@Testcontainers
class HoldTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static Database database;
    static PaymentsService paymentsService;

    @BeforeAll
    static void setUp() {
        database = new Database(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        database.migrate();
        paymentsService = new PaymentsService(database);
    }

    @Test
    void repeatedMessageHoldsTheMoneyOnce() throws SQLException {
        addAccount(1, 25000);

        assertTrue(hold(1, 7, 1, 20000));
        assertTrue(hold(1, 7, 1, 20000));

        assertBalances(1, 5000, 25000);
        assertEquals(1, messageCount(1));
    }

    @Test
    void repeatOfDeclinedHoldStaysDeclinedAfterTopUp() throws SQLException {
        addAccount(2, 5000);
        assertFalse(hold(1, 7, 2, 10000));

        topUp(2, 20000);

        assertFalse(hold(1, 7, 2, 10000));
        assertBalances(2, 25000, 25000);
    }

    @Test
    void accountsCanUseTheSameIds() throws SQLException {
        addAccount(3, 25000);
        addAccount(4, 5000);

        assertTrue(hold(1, 7, 3, 10000));
        assertFalse(hold(1, 7, 4, 10000));

        assertBalances(3, 15000, 25000);
        assertBalances(4, 5000, 5000);
    }

    @Test
    void secondHoldOnTheSamePaymentIsRefusedAndRemembered() throws SQLException {
        addAccount(5, 25000);
        assertTrue(hold(1, 7, 5, 10000));

        assertFalse(hold(2, 7, 5, 5000));

        assertBalances(5, 15000, 25000);
        assertEquals(2, messageCount(5));
    }

    private static boolean hold(int messageId, int paymentId, int accountId, long cents) throws SQLException {
        return paymentsService.hold(messageId, paymentId, accountId, cents, Timestamp.from(Instant.now()));
    }

    private static void addAccount(int accountId, long cents) throws SQLException {
        update("INSERT INTO accounts (accountID, totalCents, availableCents) VALUES (?, ?, ?)", accountId, cents, cents);
    }

    private static void topUp(int accountId, long cents) throws SQLException {
        update("UPDATE accounts SET totalCents = totalCents + ?, availableCents = availableCents + ? WHERE accountID = ?",
                cents, cents, accountId);
    }

    private static void assertBalances(int accountId, long available, long total) throws SQLException {
        assertEquals(available, number("SELECT availableCents FROM accounts WHERE accountID = ?", accountId), "available");
        assertEquals(total, number("SELECT totalCents FROM accounts WHERE accountID = ?", accountId), "total");
    }

    private static long messageCount(int accountId) throws SQLException {
        return number("SELECT count(*) FROM messages WHERE accountID = ?", accountId);
    }

    private static void update(String sql, long... values) throws SQLException {
        try (Connection conn = database.connect(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                stmt.setLong(i + 1, values[i]);
            }
            stmt.executeUpdate();
        }
    }

    private static long number(String sql, long accountId) throws SQLException {
        try (Connection conn = database.connect(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, accountId);
            try (ResultSet rs = stmt.executeQuery()) {
                assertTrue(rs.next(), "no row for account " + accountId);
                return rs.getLong(1);
            }
        }
    }
}