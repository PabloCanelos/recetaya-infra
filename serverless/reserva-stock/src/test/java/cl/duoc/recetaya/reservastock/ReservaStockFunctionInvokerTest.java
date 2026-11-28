package cl.duoc.recetaya.reservastock;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.function.adapter.aws.FunctionInvoker;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReservaStockFunctionInvokerTest {

    @Test
    void debeRechazarEventoSqsSinRegistros() {

        String propiedadAnterior = System.getProperty("MAIN_CLASS");

        System.setProperty(
                "MAIN_CLASS",
                ReservaStockApplication.class.getName()
        );

        // El evento vacío se valida antes de que se necesite una conexión HTTP.
        try (var httpClient = mockStatic(HttpClient.class)) {
            HttpClient.Builder builder = mock(HttpClient.Builder.class, RETURNS_SELF);
            when(builder.build()).thenReturn(mock(HttpClient.class));
            httpClient.when(HttpClient::newBuilder).thenReturn(builder);

            String eventoJson = """
                    {
                        "Records": []
                    }
                    """;

            ByteArrayInputStream entrada =
                    new ByteArrayInputStream(
                            eventoJson.getBytes(StandardCharsets.UTF_8)
                    );

            ByteArrayOutputStream salida =
                    new ByteArrayOutputStream();

            FunctionInvoker invocador = new FunctionInvoker();

            Exception excepcion = assertThrows(
                    Exception.class,
                    () -> invocador.handleRequest(
                            entrada,
                            salida,
                            null
                    )
            );

            Throwable causa = excepcion;
            boolean validacionEncontrada = false;

            while (causa != null) {

                if (causa instanceof IllegalArgumentException
                        && "Evento SQS sin mensajes".equals(
                        causa.getMessage())) {

                    validacionEncontrada = true;
                    break;
                }

                causa = causa.getCause();
            }

            assertTrue(
                    validacionEncontrada,
                    "El adaptador debe entregar el evento al consumidor"
            );

        } finally {

            if (propiedadAnterior == null) {
                System.clearProperty("MAIN_CLASS");
            } else {
                System.setProperty("MAIN_CLASS", propiedadAnterior);
            }
        }
    }
}
