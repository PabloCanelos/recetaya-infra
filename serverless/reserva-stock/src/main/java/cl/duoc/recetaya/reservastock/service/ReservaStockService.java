package cl.duoc.recetaya.reservastock.service;

import cl.duoc.recetaya.reservastock.client.InventarioClient;
import cl.duoc.recetaya.reservastock.client.RecetasClient;
import cl.duoc.recetaya.reservastock.dto.MedicamentoReservaDTO;
import cl.duoc.recetaya.reservastock.dto.ReservaStockMensajeDTO;
import cl.duoc.recetaya.reservastock.dto.ReservaStockRequestDTO;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.Objects;

@Service
public class ReservaStockService {

    private static final String PENDIENTE_RESERVA = "PENDIENTE_RESERVA";
    private static final String STOCK_RESERVADO = "STOCK_RESERVADO";
    private static final String RESERVA_RECHAZADA = "RESERVA_RECHAZADA";

    private final InventarioClient inventarioClient;
    private final RecetasClient recetasClient;
    private final JsonMapper jsonMapper;

    public ReservaStockService(
            InventarioClient inventarioClient,
            RecetasClient recetasClient,
            JsonMapper jsonMapper) {

        this.inventarioClient = inventarioClient;
        this.recetasClient = recetasClient;
        this.jsonMapper = jsonMapper;
    }

    public void procesar(ReservaStockMensajeDTO mensaje) {

        validarMensaje(mensaje);

        try {
            String estado = consultarEstadoReceta(mensaje.idReceta());

            if (STOCK_RESERVADO.equals(estado)
                    || RESERVA_RECHAZADA.equals(estado)
                    || "DISPENSADA".equals(estado)) {
                return;
            }

            if (!PENDIENTE_RESERVA.equals(estado)) {
                throw new IllegalStateException(
                        "Estado de receta no reconocido: " + estado);
            }

            MedicamentoReservaDTO medicamento =
                    mensaje.medicamentos().getFirst();

            ReservaStockRequestDTO solicitud =
                    new ReservaStockRequestDTO(
                            mensaje.idReceta(),
                            mensaje.idSucursal(),
                            medicamento.idMedicamento(),
                            medicamento.cantidad()
                    );

            if (existeReservaCompatible(solicitud)) {
                actualizarEstado(mensaje.idReceta(), STOCK_RESERVADO);
                return;
            }

            HttpResponse<String> respuesta =
                    inventarioClient.reservarMedicamento(solicitud);

            if (respuesta.statusCode() >= 200
                    && respuesta.statusCode() < 300) {

                validarReserva(respuesta.body(), solicitud);
                actualizarEstado(mensaje.idReceta(), STOCK_RESERVADO);
                return;
            }

            if (respuesta.statusCode() == 409
                    && existeReservaCompatible(solicitud)) {

                actualizarEstado(mensaje.idReceta(), STOCK_RESERVADO);
                return;
            }

            if (respuesta.statusCode() == 400
                    && "Stock insuficiente para realizar la reserva"
                    .equals(jsonMapper.readTree(respuesta.body())
                            .path("mensaje").asString())) {

                String estadoFinal = existeReservaCompatible(solicitud)
                        ? STOCK_RESERVADO
                        : RESERVA_RECHAZADA;
                actualizarEstado(mensaje.idReceta(), estadoFinal);
                return;
            }

            throw new IllegalStateException(
                    "Inventario respondió HTTP " + respuesta.statusCode());

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Procesamiento de reserva interrumpido", e);

        } catch (IOException e) {

            throw new IllegalStateException(
                    "Error de comunicación entre microservicios", e);
        }
    }

    private void validarMensaje(ReservaStockMensajeDTO mensaje) {

        if (mensaje == null
                || !esPositivo(mensaje.idReceta())
                || !esPositivo(mensaje.idSucursal())
                || mensaje.medicamentos() == null
                || mensaje.medicamentos().size() != 1) {

            throw new IllegalArgumentException(
                    "La solicitud debe contener una receta, "
                            + "una sucursal y exactamente un medicamento");
        }

        MedicamentoReservaDTO medicamento =
                mensaje.medicamentos().getFirst();

        if (medicamento == null
                || !esPositivo(medicamento.idMedicamento())
                || !esPositivo(medicamento.cantidad())) {

            throw new IllegalArgumentException(
                    "Medicamento o cantidad inválidos");
        }
    }

    private boolean esPositivo(Integer valor) {
        return valor != null && valor > 0;
    }

    private String consultarEstadoReceta(Integer idReceta)
            throws IOException, InterruptedException {

        HttpResponse<String> respuesta =
                recetasClient.buscarReceta(idReceta);

        if (respuesta.statusCode() != 200) {
            throw new IllegalStateException(
                    "No fue posible consultar la receta: HTTP "
                            + respuesta.statusCode());
        }

        return jsonMapper.readTree(respuesta.body())
                .path("estado").asString();
    }

    private boolean existeReservaCompatible(
            ReservaStockRequestDTO solicitud)
            throws IOException, InterruptedException {

        HttpResponse<String> respuesta =
                inventarioClient.buscarReservaPorReceta(
                        solicitud.idReceta());

        if (respuesta.statusCode() == 404) {
            return false;
        }

        if (respuesta.statusCode() != 200) {
            throw new IllegalStateException(
                    "Error consultando reserva: HTTP "
                            + respuesta.statusCode());
        }

        validarReserva(respuesta.body(), solicitud);

        return true;
    }

    private void validarReserva(
            String contenido,
            ReservaStockRequestDTO solicitud) {

        var reserva = jsonMapper.readTree(contenido);
        var detalles = reserva.path("detalles");

        boolean compatible =
                Objects.equals(
                        reserva.path("idReceta").asInt(),
                        solicitud.idReceta())
                        && Objects.equals(
                        reserva.path("idSucursal").asInt(),
                        solicitud.idSucursal())
                        && "ACTIVA".equals(reserva.path("estado").asString())
                        && detalles.isArray()
                        && detalles.size() == 1
                        && Objects.equals(
                        detalles.get(0).path("idMedicamento").asInt(),
                        solicitud.idMedicamento())
                        && Objects.equals(
                        detalles.get(0).path("cantidad").asInt(),
                        solicitud.cantidad());

        if (!compatible) {
            throw new IllegalStateException(
                    "La reserva existente no coincide con la solicitud");
        }
    }

    private void actualizarEstado(
            Integer idReceta,
            String estado)
            throws IOException, InterruptedException {

        HttpResponse<String> respuesta =
                recetasClient.actualizarEstado(idReceta, estado);

        if (respuesta.statusCode() >= 200
                && respuesta.statusCode() < 300) {
            return;
        }

        if (estado.equals(consultarEstadoReceta(idReceta))) {
            return;
        }

        throw new IllegalStateException(
                "No fue posible actualizar el estado de la receta: HTTP "
                        + respuesta.statusCode());
    }
}
