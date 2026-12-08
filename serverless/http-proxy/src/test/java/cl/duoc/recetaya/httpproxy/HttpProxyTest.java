package cl.duoc.recetaya.httpproxy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HttpProxyTest {
    private final HttpProxy proxy = new HttpProxy("127.0.0.1", request -> fail("No se esperaba contactar el backend"));

    @ParameterizedTest
    @CsvSource({
            "POST,/api/v1/auth/login,18081", "GET,/api/v1/usuarios,18081",
            "GET,/api/v1/recetas,18080", "POST,/api/v1/recetas,18080",
            "GET,/api/v1/medicamentos,18082", "POST,/api/v1/medicamentos,18082",
            "GET,/api/v1/dispensaciones,18084"
    })
    void mapsOnlyExplicitBackends(String method, String path, int port) {
        var request = proxy.request(new HttpProxy.Event("2.0", method + " " + path, "q=a%2Fb&q=c",
                Map.of("Authorization", "Bearer synthetic-test-value", "Host", "untrusted.invalid"), null, false, null));
        assertEquals(method, request.method());
        assertEquals("http://127.0.0.1:" + port + path + "?q=a%2Fb&q=c", request.uri().toString());
        assertEquals("Bearer synthetic-test-value", request.headers().firstValue("Authorization").orElseThrow());
        assertTrue(request.headers().firstValue("Host").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"GET /api/v1/reservas", "PATCH /api/v1/recetas/1", "$default"})
    void rejectsUnlistedRoutes(String key) {
        assertEquals(404, proxy.handleRequest(new HttpProxy.Event("2.0", key, null, null, null, false, null), null)
                .statusCode());
    }

    @Test
    void rejectsFragmentAndMalformedBody() {
        String route = "POST /api/v1/recetas";
        assertEquals(400, proxy.handleRequest(new HttpProxy.Event("2.0", route, "x=#fragment", null, null, false, null),
                null).statusCode());
        assertEquals(400, proxy.handleRequest(new HttpProxy.Event("2.0", route, null, null, "%%%", true, null),
                null).statusCode());
    }

    @Test
    void trustsOnlyTheAuthorizerContextForDispensation() {
        String route = "POST /api/v1/dispensaciones";
        var headers = Map.of("x-recetaya-pharmacist-id", "999");
        var untrusted = new HttpProxy.Event("2.0", route, null, headers, "{}", false, null);
        assertEquals(403, proxy.handleRequest(untrusted, null).statusCode());
        var context = Map.<String, Object>of("authorizer", Map.of("lambda", Map.of("idFarmaceutico", "42")));
        var verified = new HttpProxy.Event("2.0", route, null, headers, "{}", false, context);
        var request = proxy.request(verified);
        assertEquals(18084, request.uri().getPort());
        assertEquals("42", request.headers().firstValue("X-RecetaYa-Pharmacist-Id").orElseThrow());
    }

    @Test
    void rejectsOtherPayloadVersions() {
        assertEquals(404, proxy.handleRequest(new HttpProxy.Event("1.0", "GET /api/v1/recetas",
                null, null, null, false, null), null).statusCode());
    }
    @Test
    void reportsTransportFailuresWithoutDisclosingDetails() {
        var event = new HttpProxy.Event("2.0", "GET /api/v1/recetas", null, null, null, false, null);
        var timeout = new HttpProxy("127.0.0.1", request -> { throw new HttpTimeoutException("private"); });
        var unavailable = new HttpProxy("127.0.0.1", request -> { throw new IOException("private"); });
        assertEquals(504, timeout.handleRequest(event, null).statusCode());
        var result = unavailable.handleRequest(event, null);
        assertEquals(502, result.statusCode());
        assertFalse(result.body().contains("private"));
    }
}
