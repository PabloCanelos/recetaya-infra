package cl.duoc.recetaya.reservastock.dto;

import java.util.List;

public record ReservaStockResponseDTO(
        Integer idReserva,
        Integer idReceta,
        Integer idSucursal,
        String estado,
        List<MedicamentoReservaDTO> detalles
) {
}