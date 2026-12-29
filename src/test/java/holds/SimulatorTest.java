package holds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import holds.domain.Account;
import holds.domain.MessageType;
import holds.repositories.AccountsRepository;
import holds.repositories.Database;
import holds.services.PaymentsService;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Sends random messages from several threads, then checks that the money adds up.
 * The seed fixes which messages are sent, but not how the threads overlap.
 * It would break without the lock logic.
 */
@Testcontainers
class SimulatorTest {

    private static final int ACCOUNTS = 5;
    private static final int PAYMENTS_PER_ACCOUNT = 150;
    private static final int MESSAGES = 2_000;
    private static final int THREADS = 8;
    private static final long STARTING_CENTS = 500_000;
    private static final long MAX_CENTS = 10_000;

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    record Message(MessageType type, int id, int paymentId, int accountId, long cents) {}

    @Test
    void moneyAlwaysAddsUp() throws Exception {
        Database database = new Database(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        database.migrate();
        AccountsRepository accountsRepository = new AccountsRepository(database);
        for (int id = 1; id <= ACCOUNTS; id++) {
            assertTrue(accountsRepository.create(id, STARTING_CENTS));
        }

        long seed = System.nanoTime();
        List<Message> messages = randomMessages(new Random(seed));
        List<Boolean> answers = sendAll(new PaymentsService(database), messages);

        System.out.println("Seed " + seed + ": sent " + messages.size() + " messages, accepted "
                + answers.stream().filter(accepted -> accepted).count());

        assertRepeatsGetTheSameAnswer(messages, answers);
        for (int id = 1; id <= ACCOUNTS; id++) {
            String where = "account " + id + ", seed " + seed;
            Account account = accountsRepository.find(id).orElseThrow();
            long charged = sumOfPayments(database, id, "COMPLETED");
            long held = sumOfPayments(database, id, "HOLD");

            assertEquals(STARTING_CENTS - charged, account.totalCents(), "total, " + where);
            assertEquals(account.totalCents() - held, account.availableCents(), "available, " + where);
        }
    }

    /** About one message in five is sent twice in a row, so the two copies are likely to overlap. */
    static List<Message> randomMessages(Random random) {
        List<Message> messages = new ArrayList<>();
        for (int id = 1; id <= MESSAGES; id++) {
            int roll = random.nextInt(10);
            MessageType type = roll < 5 ? MessageType.HOLD : roll < 8 ? MessageType.CHARGE : MessageType.CANCEL;
            Message message = new Message(
                    type,
                    id,
                    1 + random.nextInt(PAYMENTS_PER_ACCOUNT),
                    1 + random.nextInt(ACCOUNTS),
                    1 + random.nextLong(MAX_CENTS));
            messages.add(message);
            if (random.nextInt(5) == 0) {
                messages.add(message);
            }
        }
        return messages;
    }

    static List<Boolean> sendAll(PaymentsService paymentsService, List<Message> messages) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (Message message : messages) {
                futures.add(pool.submit(() -> send(paymentsService, message)));
            }
            List<Boolean> answers = new ArrayList<>();
            for (Future<Boolean> future : futures) {
                answers.add(future.get());
            }
            return answers;
        } finally {
            pool.shutdownNow();
        }
    }

    private static boolean send(PaymentsService paymentsService, Message m) throws SQLException {
        Timestamp now = Timestamp.from(Instant.now());
        return switch (m.type()) {
            case HOLD -> paymentsService.hold(m.id(), m.paymentId(), m.accountId(), m.cents(), now);
            case CHARGE -> paymentsService.charge(m.id(), m.paymentId(), m.accountId(), m.cents(), now);
            case CANCEL -> paymentsService.cancel(m.id(), m.paymentId(), m.accountId(), now);
        };
    }

    static void assertRepeatsGetTheSameAnswer(List<Message> messages, List<Boolean> answers) {
        Map<Message, Boolean> firstAnswers = new HashMap<>();
        for (int i = 0; i < messages.size(); i++) {
            Boolean first = firstAnswers.putIfAbsent(messages.get(i), answers.get(i));
            assertTrue(first == null || first.equals(answers.get(i)), "different answers for " + messages.get(i));
        }
    }

    private static long sumOfPayments(Database database, int accountId, String state) throws SQLException {
        String sql = "SELECT coalesce(sum(paymentCents), 0) FROM payments WHERE accountID = ? AND upper(state::text) = ?";
        try (var conn = database.connect(); var stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, accountId);
            stmt.setString(2, state);
            try (var rs = stmt.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }
}