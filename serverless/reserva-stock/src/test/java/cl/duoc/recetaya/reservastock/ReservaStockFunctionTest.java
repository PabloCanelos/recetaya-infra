package cl.duoc.recetaya.reservastock;

import cl.duoc.recetaya.reservastock.dto.MedicamentoReservaDTO;
import cl.duoc.recetaya.reservastock.dto.ReservaStockMensajeDTO;
import cl.duoc.recetaya.reservastock.function.ReservaStockFunction;
import cl.duoc.recetaya.reservastock.service.ReservaStockService;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReservaStockFunctionTest {

    private ReservaStockService servicio;
    private Consumer<SQSEvent> consumidor;

    private static final String MENSAJE_JSON = """
            {
                "idReceta": 123,
                "idSucursal": 1,
                "medicamentos": [
                    {
                        "idMedicamento": 2,
                        "cantidad": 1
                    }
                ]
            }
            """;

    private static final ReservaStockMensajeDTO MENSAJE_ESPERADO =
            new ReservaStockMensajeDTO(
                    123,
                    1,
                    List.of(new MedicamentoReservaDTO(2, 1))
            );

    @BeforeEach
    void configurar() {

        servicio = mock(ReservaStockService.class);

        consumidor = new ReservaStockFunction()
                .procesarReserva(
                        servicio,
                        JsonMapper.builder().build()
                );
    }

    @Test
    void debeProcesarEventoSqsCorrectamente() {

        SQSEvent evento = crearEvento(MENSAJE_JSON);

        assertDoesNotThrow(() -> consumidor.accept(evento));

        verify(servicio).procesar(MENSAJE_ESPERADO);
    }

    @Test
    void debeRechazarEventoVacio() {

        SQSEvent evento = new SQSEvent();
        evento.setRecords(List.of());

        assertThrows(
                IllegalArgumentException.class,
                () -> consumidor.accept(evento)
        );

        verifyNoInteractions(servicio);
    }

    @Test
    void debeRechazarJsonInvalido() {

        SQSEvent evento = crearEvento("JSON invalido");

        assertThrows(
                RuntimeException.class,
                () -> consumidor.accept(evento)
        );

        verifyNoInteractions(servicio);
    }

    @Test
    void debePropagarErrorDelServicio() {

        SQSEvent evento = crearEvento(MENSAJE_JSON);

        doThrow(new IllegalStateException("Error temporal"))
                .when(servicio)
                .procesar(MENSAJE_ESPERADO);

        assertThrows(
                IllegalStateException.class,
                () -> consumidor.accept(evento)
        );

        verify(servicio).procesar(MENSAJE_ESPERADO);
    }

    private SQSEvent crearEvento(String contenido) {

        SQSEvent.SQSMessage mensaje =
                new SQSEvent.SQSMessage();

        mensaje.setBody(contenido);

        SQSEvent evento = new SQSEvent();

        evento.setRecords(List.of(mensaje));

        return evento;
    }
}