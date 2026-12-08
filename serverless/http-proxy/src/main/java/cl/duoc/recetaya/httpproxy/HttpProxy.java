package cl.duoc.recetaya.httpproxy;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class HttpProxy implements RequestHandler<HttpProxy.Event, HttpProxy.Result> {
    private static final Map<String, Integer> PORTS = Map.of(
            "POST /api/v1/auth/login", 18081,
            "GET /api/v1/usuarios", 18081,
            "GET /api/v1/recetas", 18080,
            "POST /api/v1/recetas", 18080,
            "GET /api/v1/medicamentos", 18082,
            "POST /api/v1/medicamentos", 18082,
            "GET /api/v1/dispensaciones", 18084,
            "POST /api/v1/dispensaciones", 18084);
    private final String host;
    private final Transport transport;

    public HttpProxy() {
        this(System.getenv("SWARM_PRIVATE_HOST"), defaultTransport());
    }

    private static Transport defaultTransport() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return request -> client.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    HttpProxy(String host, Transport transport) {
        if (host == null || !host.matches("[a-zA-Z0-9.-]+")) {
            throw new IllegalArgumentException("SWARM_PRIVATE_HOST inválido");
        }
        this.host = host;
        this.transport = transport;
    }

    @Override
    public Result handleRequest(Event event, Context context) {
        if (event == null || !"2.0".equals(event.version()) || !PORTS.containsKey(
                event.routeKey() == null ? "" : event.routeKey())) {
            return error(404, "Ruta desconocida");
        }
        if ("POST /api/v1/dispensaciones".equals(event.routeKey()) && pharmacistId(event) == null) {
            return error(403, "Identidad de farmacia no verificada");
        }
        try {
            HttpResponse<byte[]> upstream = transport.send(request(event));
            Map<String, String> headers = new HashMap<>();
            for (String name : new String[]{"content-type", "content-encoding", "retry-after", "www-authenticate"}) {
                upstream.headers().firstValue(name).ifPresent(value -> headers.put(name, value));
            }
            headers.put("cache-control", "no-store");
            return new Result(upstream.statusCode(), headers,
                    Base64.getEncoder().encodeToString(upstream.body()), true);
        } catch (IllegalArgumentException e) {
            return error(400, "Solicitud inválida");
        } catch (HttpTimeoutException e) {
            return error(504, "El microservicio agotó el tiempo de espera");
        } catch (IOException e) {
            return error(502, "Microservicio no disponible");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return error(502, "Comunicación interrumpida");
        }
    }

    HttpRequest request(Event event) {
        String[] route = event.routeKey().split(" ", 2);
        String query = event.rawQueryString();
        URI uri = URI.create("http://" + host + ":" + PORTS.get(event.routeKey()) + route[1]
                + (query == null || query.isEmpty() ? "" : "?" + query));
        if (uri.getRawFragment() != null || !route[1].equals(uri.getRawPath())) {
            throw new IllegalArgumentException("Consulta inválida");
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8));
        if (event.headers() != null) {
            event.headers().forEach((name, value) -> {
                switch (name.toLowerCase(Locale.ROOT)) {
                    case "authorization", "accept", "content-type", "content-encoding" ->
                            builder.setHeader(name, value);
                    default -> { }
                }
            });
        }
        if ("POST /api/v1/dispensaciones".equals(event.routeKey())) {
            builder.setHeader("X-RecetaYa-Pharmacist-Id", pharmacistId(event));
        }
        HttpRequest.BodyPublisher body = HttpRequest.BodyPublishers.noBody();
        if (event.body() != null) {
            byte[] bytes = event.isBase64Encoded() ? Base64.getDecoder().decode(event.body())
                    : event.body().getBytes(StandardCharsets.UTF_8);
            body = HttpRequest.BodyPublishers.ofByteArray(bytes);
        }
        return builder.method(route[0], body).build();
    }

    private static String pharmacistId(Event event) {
        if (event.requestContext() == null
                || !(event.requestContext().get("authorizer") instanceof Map<?, ?> auth)
                || !(auth.get("lambda") instanceof Map<?, ?> context)
                || !(context.get("idFarmaceutico") instanceof String id)
                || !id.matches("[1-9][0-9]{0,9}")) {
            return null;
        }
        return id;
    }

    private static Result error(int status, String message) {
        return new Result(status, Map.of("content-type", "text/plain; charset=utf-8",
                "cache-control", "no-store"), message, false);
    }

    @FunctionalInterface
    interface Transport {
        HttpResponse<byte[]> send(HttpRequest request) throws IOException, InterruptedException;
    }

    public record Event(String version, String routeKey, String rawQueryString, Map<String, String> headers,
                        String body, boolean isBase64Encoded, Map<String, Object> requestContext) {}

    public record Result(int statusCode, Map<String, String> headers, String body, boolean isBase64Encoded) {}
}
