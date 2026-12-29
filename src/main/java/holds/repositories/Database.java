package holds.repositories;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;

/** Where the database is, how to migrate it and how to connect to it. */
public record Database(String url, String user, String password) {

    /** Reads the environment, falling back to the values in compose.yaml. */
    public static Database fromEnvironment() {
        return new Database(
                env("DB_URL", "jdbc:postgresql://localhost:5432/holds"),
                env("DB_USER", "holds"),
                env("DB_PASSWORD", "holds"));
    }

    /** Applies any new scripts from src/main/resources/db/migration. */
    public void migrate() {
        Flyway.configure().dataSource(url, user, password).load().migrate();
    }

    /** Opens a new connection. The caller must close it. */
    public Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private static String env(String name, String fallback) {
        return System.getenv().getOrDefault(name, fallback);
    }
}
