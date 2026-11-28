package cl.duoc.recetaya.reservastock;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.function.adapter.aws.FunctionInvoker;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class ReservaStockFunctionInvokerTest {

    @Test
    void debeRechazarEventoSqsSinRegistros() {

        String propiedadAnterior = System.getProperty("MAIN_CLASS");

        System.setProperty(
                "MAIN_CLASS",
                ReservaStockApplication.class.getName()
        );

        try {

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