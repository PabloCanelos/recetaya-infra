package cl.duoc.recetaya.jwtauthorizer;

import java.time.Clock;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtSecretSourceTest {

    @Test
    void usaSecretsManagerPorDefectoYConservaLosBytes() {
        String text = " " + "x".repeat(32) + "\n";
        var source = JwtSecretSource.configured(Map.of("JWT_SECRET_ARN", "id-prueba")::get, id -> {
            assertEquals("id-prueba", id);
            return text;
        });
        assertEquals(text, source.load());
    }

    @Test
    void permiteLaFuenteAlternativaSoloConSeleccionExplicita() {
        var environment = Map.of("JWT_SECRET_SOURCE", "environment", "JWT_SECRET", "x".repeat(32));
        var source = JwtSecretSource.configured(environment::get, id -> fail("Llamada inesperada"));
        assertEquals(environment.get("JWT_SECRET"), source.load());
    }

    @Test
    void fallaDeFormaCerradaSinRevelarLaExcepcionDeLaFuente() {
        var source = JwtSecretSource.configured(
                Map.of("JWT_SECRET_ARN", "id-prueba", "JWT_SECRET", "x".repeat(32))::get,
                id -> { throw new IllegalStateException("detalle privado de prueba"); });
        var ex = assertThrows(IllegalStateException.class,
                () -> new JwtVerifier(source, "HS256", Clock.systemUTC()));
        assertEquals("No se pudo inicializar el verificador JWT", ex.getMessage());
        assertNull(ex.getCause());
    }

    @Test
    void rechazaConfiguracionesAusentesOIncompatibles() {
        assertThrows(IllegalStateException.class, () -> JwtSecretSource.configured(name -> null));
        assertThrows(IllegalStateException.class, () -> JwtSecretSource.configured(name -> "desconocida"));
        assertThrows(IllegalStateException.class,
                () -> new JwtVerifier(() -> "corta", "HS256", Clock.systemUTC()));
        assertThrows(IllegalStateException.class,
                () -> new JwtVerifier(() -> "x".repeat(32), "HS512", Clock.systemUTC()));
        assertThrows(IllegalStateException.class,
                () -> new JwtVerifier(() -> "x".repeat(32), null, Clock.systemUTC()));
    }
}
