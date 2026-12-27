package holds;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

public final class App {

    public static void main(String[] args) throws IOException {
        Database database = Database.fromEnvironment();
        database.migrate();

        Payments payments = new Payments(database);

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/health", exchange -> health(exchange, database));
        server.createContext("/holds", exchange -> hold(exchange, payments));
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

    private static void hold(HttpExchange exchange, Payments payments) throws IOException {
        if (!exchange.getRequestMethod().equals("POST")) {
            respond(exchange, 405, "use POST");
            return;
        }
        try {
            Map<String, String> form = readForm(exchange);
            boolean accepted = payments.hold(
                    Integer.parseInt(required(form, "messageId")),
                    Integer.parseInt(required(form, "paymentId")),
                    Integer.parseInt(required(form, "accountId")),
                    Long.parseLong(required(form, "amountCents")),
                    Timestamp.from(Instant.now()));
            respond(exchange, 200, accepted ? "accepted" : "declined");
        } catch (IllegalArgumentException e) {
            respond(exchange, 400, "bad request: " + e.getMessage());
        } catch (SQLException e) {
            e.printStackTrace();
            respond(exchange, 500, "something went wrong, safe to retry");
        }
    }

    /** Reads a body such as messageId=1&paymentId=7. */
    private static Map<String, String> readForm(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> form = new HashMap<>();
        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2) {
                form.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            }
        }
        return form;
    }

    private static String required(Map<String, String> form, String name) {
        String value = form.get(name);
        if (value == null) {
            throw new IllegalArgumentException("missing " + name);
        }
        return value;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}