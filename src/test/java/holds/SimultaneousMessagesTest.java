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
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/** Each test uses its own account, because they share one database. */
@Testcontainers
class SimultaneousMessagesTest {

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

    /** Only one of the holds should be accepted! */
    @Test
    void simultaneousMessagesTest() throws SQLException, InterruptedException, ExecutionException {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 50; i++) {
                int accountID = i;
                addAccount(accountID, 25000);
                CountDownLatch start = new CountDownLatch(1);

                Future<Boolean> first = pool.submit(() -> {
                    start.await();
                    return hold(1, 1, accountID, 20000);
                });
                Future<Boolean> second = pool.submit(() -> {
                    start.await();
                    return hold(2, 2, accountID, 20000);
                });

                start.countDown();

                assertNotSame(first.get(), second.get(), "round " + i + ": exactly one hold should be accepted");
                assertBalances(accountID, 5000, 25000);
            }
        } finally {
            pool.shutdownNow();
        }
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

    class Worker extends Thread {
        private int id;
        private int i;
        private CountDownLatch latch;
        public Worker(int id, int i, CountDownLatch latch, String name) {
            super(name);
            this.id = id;
            this.i = i;
            this.latch = latch;
        }
        public void run() {
            try {
                latch.await();
                hold(id, id, i, 20000);
            } catch (SQLException | InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
    }
}