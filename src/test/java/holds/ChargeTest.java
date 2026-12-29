package holds;

import holds.repositories.Database;
import holds.services.PaymentsService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.*;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** Each test uses its own account, because they share one database. */
@Testcontainers
class ChargeTest {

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
    void holdThenChargeLess() throws SQLException {
        addAccount(1, 25000);

        assertTrue(hold(1, 12, 1, 20000));
        assertTrue(charge(2, 12, 1, 15000));

        assertBalances(1, 10000, 10000);
        assertEquals(2, messageCount(1));
    }

    @Test
    void holdThenChargeMore() throws SQLException {
        addAccount(2, 25000);

        assertTrue(hold(1, 14, 2, 20000));
        assertTrue(charge(2, 14, 2, 23000));

        assertBalances(2, 2000, 2000);
        assertEquals(2, messageCount(2));
    }

    @Test
    void holdThenChargeGoesNegative() throws SQLException {
        addAccount(3, 21000);

        assertTrue(hold(1, 15, 3, 20000));
        assertTrue(charge(2, 15, 3, 23000));

        assertBalances(3, -2000, -2000);
        assertEquals(2, messageCount(3));
    }

    @Test
    void justCharge() throws SQLException {
        addAccount(4, 25000);

        assertTrue(charge(2, 17, 4, 5000));

        assertBalances(4, 20000, 20000);
        assertEquals(1, messageCount(4));
    }

    @Test
    void holdAndChargeThenChargeAgain() throws SQLException {
        addAccount(5, 25000);

        assertTrue(hold(1, 18, 5, 20000));
        assertTrue(charge(2, 18, 5, 15000));
        assertFalse(charge(3, 18, 5, 15000));

        assertBalances(5, 10000, 10000);
        assertEquals(3, messageCount(5));
    }

    @Test
    void holdTwiceThenCharge() throws SQLException {
        addAccount(6, 25000);

        assertTrue(hold(1, 20, 6, 10000));
        assertBalances(6, 15000, 25000);
        assertTrue(hold(2, 22, 6, 5000));
        assertBalances(6, 10000, 25000);
        assertTrue(charge(3, 20, 6, 10000));
        assertBalances(6, 10000, 15000);

        assertEquals(3, messageCount(6));
    }

    @Test
    void justChargeGoesNegative() throws SQLException {
        addAccount(7, 25000);

        assertTrue(charge(2, 23, 7, 30000));

        assertBalances(7, -5000, -5000);
        assertEquals(1, messageCount(7));
    }

    private static boolean hold(int messageId, int paymentId, int accountId, long cents) throws SQLException {
        return paymentsService.hold(messageId, paymentId, accountId, cents, Timestamp.from(Instant.now()));
    }

    private static boolean charge(int messageId, int paymentId, int accountId, long cents) throws SQLException {
        return paymentsService.charge(messageId, paymentId, accountId, cents, Timestamp.from(Instant.now()));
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