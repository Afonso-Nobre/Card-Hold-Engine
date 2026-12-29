package holds.repositories;

import holds.domain.Account;

import java.sql.SQLException;
import java.util.Optional;

/** Creates and reads accounts, so the API can be tried without writing SQL. */
public class AccountsRepository {

    private final Database db;

    public AccountsRepository(Database db) {
        this.db = db;
    }

    /** Opens an account. Returns false if the ID is already taken. */
    public boolean create(int accountID, long cents) throws SQLException {
        String sql = "INSERT INTO accounts (accountID, totalCents, availableCents) VALUES (?, ?, ?) ON CONFLICT DO NOTHING";
        try (var conn = db.connect(); var stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, accountID);
            stmt.setLong(2, cents);
            stmt.setLong(3, cents);
            return stmt.executeUpdate() == 1;
        }
    }

    public Optional<Account> find(int accountID) throws SQLException {
        String sql = "SELECT totalCents, availableCents FROM accounts WHERE accountID = ?";
        try (var conn = db.connect(); var stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, accountID);
            try (var rs = stmt.executeQuery()) {
                return rs.next()
                        ? Optional.of(new Account(rs.getLong("totalCents"), rs.getLong("availableCents")))
                        : Optional.empty();
            }
        }
    }
}