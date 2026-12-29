package holds;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import holds.repositories.AccountsRepository;
import holds.repositories.Database;
import holds.services.PaymentsService;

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

/** Starts the HTTP API. Each handler reads the request and passes it to Payments or Accounts. */
public final class App {

    private record Response(int status, String body) {}

    private interface Handler {
        Response handle(Map<String, String> form) throws SQLException;
    }

    public static void main(String[] args) throws IOException {
        Database database = Database.fromEnvironment();
        database.migrate();
        PaymentsService paymentsService = new PaymentsService(database);
        AccountsRepository accountsRepository = new AccountsRepository(database);

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/health", exchange -> run(exchange, () -> {
            database.connect().close();
            return new Response(200, "ok");
        }));

        post(server, "/holds", form -> answer(paymentsService.hold(
                id(form, "messageId"), id(form, "paymentId"), id(form, "accountId"), amount(form), now())));

        post(server, "/charges", form -> answer(paymentsService.charge(
                id(form, "messageId"), id(form, "paymentId"), id(form, "accountId"), amount(form), now())));

        post(server, "/cancels", form -> answer(paymentsService.cancel(
                id(form, "messageId"), id(form, "paymentId"), id(form, "accountId"), now())));

        post(server, "/accounts", form -> accountsRepository.create(id(form, "accountId"), amount(form))
                ? new Response(201, "created")
                : new Response(409, "account already exists"));

        server.createContext("/accounts/", exchange -> run(exchange, () -> {
            String path = exchange.getRequestURI().getPath();
            int accountId = Integer.parseInt(path.substring("/accounts/".length()));
            return accountsRepository.find(accountId)
                    .map(a -> new Response(200, "available=" + a.availableCents() + " total=" + a.totalCents()))
                    .orElse(new Response(404, "no such account"));
        }));

        server.start();
        System.out.println("Listening on http://localhost:8080");
    }

    private static void post(HttpServer server, String path, Handler handler) {
        server.createContext(path, exchange -> run(exchange, () -> exchange.getRequestMethod().equals("POST")
                ? handler.handle(readForm(exchange))
                : new Response(405, "use POST")));
    }

    private interface Action {
        Response run() throws IOException, SQLException;
    }

    /** Runs the action and turns failures into HTTP errors. */
    private static void run(HttpExchange exchange, Action action) throws IOException {
        Response response;
        try {
            response = action.run();
        } catch (IllegalArgumentException e) {
            response = new Response(400, "bad request: " + e.getMessage());
        } catch (SQLException e) {
            e.printStackTrace();
            response = new Response(500, "database error, send the same message again");
        }
        byte[] bytes = (response.body() + "\n").getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(response.status(), bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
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

    private static int id(Map<String, String> form, String name) {
        return Integer.parseInt(required(form, name));
    }

    private static long amount(Map<String, String> form) {
        long cents = Long.parseLong(required(form, "amountCents"));
        if (cents <= 0) {
            throw new IllegalArgumentException("amountCents must be above 0");
        }
        return cents;
    }

    private static String required(Map<String, String> form, String name) {
        String value = form.get(name);
        if (value == null) {
            throw new IllegalArgumentException("missing " + name);
        }
        return value;
    }

    private static Response answer(boolean accepted) {
        return new Response(200, accepted ? "accepted" : "declined");
    }

    private static Timestamp now() {
        return Timestamp.from(Instant.now());
    }
}