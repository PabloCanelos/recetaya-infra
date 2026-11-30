package cl.duoc.recetaya.reservastock;

import cl.duoc.recetaya.reservastock.client.InventarioClient;
import cl.duoc.recetaya.reservastock.client.RecetasClient;
import cl.duoc.recetaya.reservastock.dto.MedicamentoReservaDTO;
import cl.duoc.recetaya.reservastock.dto.ReservaStockMensajeDTO;
import cl.duoc.recetaya.reservastock.dto.ReservaStockRequestDTO;
import cl.duoc.recetaya.reservastock.service.ReservaStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReservaStockServiceTest {

    private InventarioClient inventarioClient;
    private RecetasClient recetasClient;
    private ReservaStockService servicio;

    private static final ReservaStockMensajeDTO MENSAJE =
            new ReservaStockMensajeDTO(
                    123,
                    1,
                    List.of(new MedicamentoReservaDTO(2, 1))
            );

    private static final ReservaStockRequestDTO SOLICITUD =
            new ReservaStockRequestDTO(123, 1, 2, 1);

    private static final String STOCK_INSUFICIENTE = """
            {
                "mensaje": "Stock insuficiente para realizar la reserva"
            }
            """;

    private static final String RESERVA_ACTIVA = """
            {
                "idReserva": 10,
                "idReceta": 123,
                "idSucursal": 1,
                "estado": "ACTIVA",
                "detalles": [
                    {
                        "idMedicamento": 2,
                        "cantidad": 1
                    }
                ]
            }
            """;

    @BeforeEach
    void configurar() {

        inventarioClient = mock(InventarioClient.class);
        recetasClient = mock(RecetasClient.class);

        servicio = new ReservaStockService(
                inventarioClient,
                recetasClient,
                JsonMapper.builder().build()
        );
    }

    @Test
    void debeReservarStockCorrectamente() throws Exception {

        simularRecetaPendiente();

        doReturn(respuesta(404, "{}"))
                .when(inventarioClient)
                .buscarReservaPorReceta(123);

        doReturn(respuesta(201, RESERVA_ACTIVA))
                .when(inventarioClient)
                .reservarMedicamento(SOLICITUD);

        doReturn(respuesta(200, "{}"))
                .when(recetasClient)
                .actualizarEstado(123, "STOCK_RESERVADO");

        assertDoesNotThrow(() -> servicio.procesar(MENSAJE));

        verify(inventarioClient)
                .reservarMedicamento(SOLICITUD);

        verify(recetasClient)
                .actualizarEstado(123, "STOCK_RESERVADO");
    }

    @Test
    void debeRechazarReservaPorStockInsuficiente() throws Exception {

        simularRecetaPendiente();

        doReturn(respuesta(404, "{}"))
                .when(inventarioClient)
                .buscarReservaPorReceta(123);

        doReturn(respuesta(400, STOCK_INSUFICIENTE))
                .when(inventarioClient)
                .reservarMedicamento(SOLICITUD);

        doReturn(respuesta(200, "{}"))
                .when(recetasClient)
                .actualizarEstado(123, "RESERVA_RECHAZADA");

        assertDoesNotThrow(() -> servicio.procesar(MENSAJE));

        var orden = inOrder(inventarioClient, recetasClient);
        orden.verify(inventarioClient).buscarReservaPorReceta(123);
        orden.verify(inventarioClient).reservarMedicamento(SOLICITUD);
        orden.verify(inventarioClient).buscarReservaPorReceta(123);
        orden.verify(recetasClient).actualizarEstado(123, "RESERVA_RECHAZADA");
        verify(recetasClient)
                .actualizarEstado(123, "RESERVA_RECHAZADA");
        verify(recetasClient, never())
                .actualizarEstado(123, "STOCK_RESERVADO");
    }

    @Test
    void debeConfirmarReservaConcurrenteAnteStockInsuficiente() throws Exception {
        simularRecetaPendiente();
        doReturn(respuesta(404, "{}"), respuesta(200, RESERVA_ACTIVA))
                .when(inventarioClient)
                .buscarReservaPorReceta(123);
        doReturn(respuesta(400, STOCK_INSUFICIENTE))
                .when(inventarioClient)
                .reservarMedicamento(SOLICITUD);
        doReturn(respuesta(200, "{}"))
                .when(recetasClient)
                .actualizarEstado(123, "STOCK_RESERVADO");

        assertDoesNotThrow(() -> servicio.procesar(MENSAJE));

        var orden = inOrder(inventarioClient, recetasClient);
        orden.verify(inventarioClient).buscarReservaPorReceta(123);
        orden.verify(inventarioClient).reservarMedicamento(SOLICITUD);
        orden.verify(inventarioClient).buscarReservaPorReceta(123);
        orden.verify(recetasClient).actualizarEstado(123, "STOCK_RESERVADO");
        verify(recetasClient, never())
                .actualizarEstado(123, "RESERVA_RECHAZADA");
    }

    @Test
    void debeRecuperarReservaSiFalloLaActualizacionDeEstado() throws Exception {
        simularRecetaPendiente();
        doReturn(respuesta(404, "{}"), respuesta(200, RESERVA_ACTIVA))
                .when(inventarioClient)
                .buscarReservaPorReceta(123);
        doReturn(respuesta(201, RESERVA_ACTIVA))
                .when(inventarioClient)
                .reservarMedicamento(SOLICITUD);
        doReturn(respuesta(503, "{}"), respuesta(200, "{}"))
                .when(recetasClient)
                .actualizarEstado(123, "STOCK_RESERVADO");

        assertThrows(IllegalStateException.class, () -> servicio.procesar(MENSAJE));
        assertDoesNotThrow(() -> servicio.procesar(MENSAJE));

        verify(inventarioClient, times(2)).buscarReservaPorReceta(123);
        verify(inventarioClient).reservarMedicamento(SOLICITUD);
        verify(recetasClient, times(2)).actualizarEstado(123, "STOCK_RESERVADO");
    }

    @Test
    void debeReutilizarReservaExistente() throws Exception {

        simularRecetaPendiente();

        doReturn(respuesta(200, RESERVA_ACTIVA))
                .when(inventarioClient)
                .buscarReservaPorReceta(123);

        doReturn(respuesta(200, "{}"))
                .when(recetasClient)
                .actualizarEstado(123, "STOCK_RESERVADO");

        assertDoesNotThrow(() -> servicio.procesar(MENSAJE));

        verify(inventarioClient, never())
                .reservarMedicamento(any());

        verify(recetasClient)
                .actualizarEstado(123, "STOCK_RESERVADO");
    }

    @Test
    void debeIgnorarRecetaYaProcesada() throws Exception {

        doReturn(respuesta(200, """
                {
                    "estado": "STOCK_RESERVADO"
                }
                """))
                .when(recetasClient)
                .buscarReceta(123);

        assertDoesNotThrow(() -> servicio.procesar(MENSAJE));

        verifyNoInteractions(inventarioClient);

        verify(recetasClient, never())
                .actualizarEstado(anyInt(), anyString());
    }

    @Test
    void debePropagarErrorDeComunicacion() throws Exception {

        simularRecetaPendiente();

        when(inventarioClient.buscarReservaPorReceta(123))
                .thenThrow(new IOException("Conexion interrumpida"));

        assertThrows(
                IllegalStateException.class,
                () -> servicio.procesar(MENSAJE)
        );

        verify(recetasClient, never())
                .actualizarEstado(anyInt(), anyString());
    }

    @Test
    void debeRechazarMensajeInvalido() {

        ReservaStockMensajeDTO mensajeInvalido =
                new ReservaStockMensajeDTO(
                        123,
                        1,
                        List.of()
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> servicio.procesar(mensajeInvalido)
        );

        verifyNoInteractions(inventarioClient, recetasClient);
    }

    private void simularRecetaPendiente() throws Exception {

        doReturn(respuesta(200, """
                {
                    "estado": "PENDIENTE_RESERVA"
                }
                """))
                .when(recetasClient)
                .buscarReceta(123);
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> respuesta(
            int codigo,
            String contenido) {

        HttpResponse<String> respuesta = mock(HttpResponse.class);

        when(respuesta.statusCode()).thenReturn(codigo);
        when(respuesta.body()).thenReturn(contenido);

        return respuesta;
    }
}
