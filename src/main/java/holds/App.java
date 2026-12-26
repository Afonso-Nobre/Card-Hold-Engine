package holds;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.concurrent.Executors;

public final class App {

    public static void main(String[] args) throws IOException {
        Database database = Database.fromEnvironment();
        database.migrate();

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/health", exchange -> health(exchange, database));
        server.start();
        System.out.println("Listening on http://localhost:8080");
    }

    private static void health(HttpExchange exchange, Database database) throws IOException {
        try (var connection = database.connect()) {
            respond(exchange, 200, "ok");
        } catch (SQLException e) {
            respond(exchange, 503, "database unavailable");
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
