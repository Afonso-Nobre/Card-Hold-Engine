package holds;

import static org.junit.jupiter.api.Assertions.assertTrue;

import holds.repositories.Database;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class DatabaseTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Test
    void migratesAndConnects() throws Exception {
        var database = new Database(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());

        database.migrate();

        try (var connection = database.connect()) {
            assertTrue(connection.isValid(1));
        }
    }
}
