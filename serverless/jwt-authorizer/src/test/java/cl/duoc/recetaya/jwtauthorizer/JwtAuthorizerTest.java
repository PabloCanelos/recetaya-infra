package cl.duoc.recetaya.jwtauthorizer;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthorizerTest {

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String TEST_KEY = "á".repeat(16);
    private static final String READ_RECETAS = "GET /api/v1/recetas";
    private final JwtAuthorizer authorizer = new JwtAuthorizer(
            new JwtVerifier(() -> TEST_KEY, "HS256", CLOCK));

    @ParameterizedTest
    @CsvSource({
        "GET /api/v1/usuarios, MEDICO, true",
        "GET /api/v1/usuarios, FARMACEUTICO, true",
        "GET /api/v1/recetas, MEDICO, true",
        "GET /api/v1/recetas, FARMACEUTICO, true",
        "POST /api/v1/recetas, MEDICO, true",
        "POST /api/v1/recetas, FARMACEUTICO, false",
        "GET /api/v1/medicamentos, MEDICO, true",
        "GET /api/v1/medicamentos, FARMACEUTICO, true",
        "POST /api/v1/medicamentos, FARMACEUTICO, true",
        "POST /api/v1/medicamentos, MEDICO, false",
        "GET /api/v1/dispensaciones, FARMACEUTICO, true",
        "GET /api/v1/dispensaciones, MEDICO, false",
        "POST /api/v1/dispensaciones, MEDICO, false",
        "GET /api/v1/recetas, ADMIN, false"
    })
    void aplicaLaPoliticaRegistrada(String route, String role, boolean expected) {
        assertEquals(Map.of("isAuthorized", expected), authorizer.handleRequest(
                event(route, Map.of("authorization", "Bearer " + sign(token(role), TEST_KEY))), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST /api/v1/auth/login", "POST /api/v1/reservas",
        "PATCH /api/v1/recetas/1/estado", "PUT /api/v1/recetas", "GET /recetas",
        "GET /api/v1/recetas/123", "GET /api/v1/recetas/", "GET /api/v1/desconocida"})
    void deniegaRutasNoRegistradas(String route) {
        assertFalse(authorized(route, sign(token("MEDICO"), TEST_KEY)));
    }

    @Test
    void transmiteLaIdentidadFirmadaSoloAlPostDeDispensacion() {
        var response = authorizer.handleRequest(event("POST /api/v1/dispensaciones",
                Map.of("authorization", "Bearer " + sign(token("FARMACEUTICO"), TEST_KEY))), null);
        assertEquals(Map.of("isAuthorized", true, "context", Map.of("idFarmaceutico", "42")), response);
    }

    @Test
    void aceptaElAlgoritmoAutomaticoDeAuthParaCadaLongitud() {
        for (var entry : Map.of("HS256", 32, "HS384", 48, "HS512", 64).entrySet()) {
            String key = "k".repeat(entry.getValue());
            var handler = new JwtAuthorizer(new JwtVerifier(() -> key, entry.getKey(), CLOCK));
            assertEquals(Map.of("isAuthorized", true), handler.handleRequest(
                    event(READ_RECETAS, Map.of("Authorization", "Bearer " + sign(token("MEDICO"), key))), null));
        }
    }

    @Test
    void procesaElJsonV2YSerializaUnaRespuestaSimple() throws Exception {
        var mapper = new ObjectMapper();
        String json = """
                {
                  "version": "2.0",
                  "type": "REQUEST",
                  "routeKey": "GET /api/v1/recetas",
                  "rawPath": "/api/v1/recetas",
                  "headers": {"authorization": "Bearer %s"},
                  "requestContext": {"http": {"method": "GET", "path": "/api/v1/recetas"}}
                }
                """.formatted(sign(token("MEDICO"), TEST_KEY));
        Map<String, Object> event = mapper.readValue(json, new TypeReference<>() {});
        assertEquals("{\"isAuthorized\":true}",
                mapper.writeValueAsString(authorizer.handleRequest(event, null)));
    }

    @Test
    void deniegaFirmaIncorrectaYTokenAlterado() {
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO"), "z".repeat(32))));
        String original = sign(token("MEDICO"), TEST_KEY);
        String[] parts = original.split("\\.");
        String payloadAlterado = sign(token("FARMACEUTICO"), TEST_KEY).split("\\.")[1];
        assertFalse(authorized(READ_RECETAS, parts[0] + "." + payloadAlterado + "." + parts[2]));
    }

    @Test
    void deniegaOtroAlgoritmoAunqueUseLaMismaClave() {
        String sharedKey = "k".repeat(64);
        var handler = new JwtAuthorizer(new JwtVerifier(() -> sharedKey, "HS512", CLOCK));
        String token = token("MEDICO").signWith(
                Keys.hmacShaKeyFor(sharedKey.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256).compact();
        assertEquals(Map.of("isAuthorized", false), handler.handleRequest(
                event(READ_RECETAS, Map.of("authorization", "Bearer " + token)), null));
    }

    @Test
    void deniegaTokensSinFirmaYVencidos() {
        assertFalse(authorized(READ_RECETAS, token("MEDICO").compact()));
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO").expiration(Date.from(NOW.minusSeconds(1))), TEST_KEY)));
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO").expiration(Date.from(NOW)), TEST_KEY)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sub", "idUsuario", "rol", "iat", "exp"})
    void deniegaCadaClaimObligatorioAusente(String claim) {
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO").claim(claim, null), TEST_KEY)));
    }

    @Test
    void deniegaClaimsConTiposOValoresInvalidos() {
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO").claim("idUsuario", "42"), TEST_KEY)));
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO").claim("idUsuario", 0), TEST_KEY)));
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO").claim("rol", 42), TEST_KEY)));
        assertFalse(authorized(READ_RECETAS, sign(token("MEDICO").issuedAt(Date.from(NOW.plusSeconds(10))), TEST_KEY)));
    }

    @Test
    void deniegaEncabezadosAusentesAmbiguosOMalformados() {
        String bearer = "Bearer " + sign(token("MEDICO"), TEST_KEY);
        for (Map<String, String> headers : List.of(
                Map.<String, String>of(),
                Map.of("authorization", "Bearer inválido"),
                Map.of("authorization", bearer + "," + bearer),
                Map.of("authorization", bearer, "Authorization", bearer))) {
            assertEquals(Map.of("isAuthorized", false),
                    authorizer.handleRequest(event(READ_RECETAS, headers), null));
        }
    }

    @Test
    void deniegaEventosInvalidosYMetodoInconsistente() {
        var wrongMethod = new HashMap<>(event(READ_RECETAS,
                Map.of("authorization", "Bearer " + sign(token("MEDICO"), TEST_KEY))));
        wrongMethod.put("requestContext", Map.of("http", Map.of("method", "POST")));
        assertEquals(Map.of("isAuthorized", false), authorizer.handleRequest(wrongMethod, null));
        assertEquals(Map.of("isAuthorized", false), authorizer.handleRequest(Map.of("version", "1.0"), null));
        assertEquals(Map.of("isAuthorized", false), authorizer.handleRequest(null, null));
    }

    private boolean authorized(String route, String token) {
        return (Boolean) authorizer.handleRequest(event(route, Map.of("authorization", "Bearer " + token)),
                null).get("isAuthorized");
    }

    private static Map<String, Object> event(String routeKey, Map<String, String> headers) {
        String[] route = routeKey.split(" ", 2);
        return Map.of("version", "2.0", "type", "REQUEST", "routeKey", routeKey,
                "rawPath", route[1], "headers", headers,
                "requestContext", Map.of("http", Map.of("method", route[0], "path", route[1])));
    }

    private static JwtBuilder token(String role) {
        return Jwts.builder()
                .subject("persona@example.test")
                .claim("idUsuario", 42)
                .claim("rol", role)
                .issuedAt(Date.from(NOW.minusSeconds(60)))
                .expiration(Date.from(NOW.plusSeconds(3540)));
    }

    private static String sign(JwtBuilder token, String key) {
        return token.signWith(Keys.hmacShaKeyFor(key.getBytes(StandardCharsets.UTF_8))).compact();
    }
}
