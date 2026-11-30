package cl.duoc.recetaya.reservastock.dto;

import java.util.List;

public record ReservaStockMensajeDTO(
        Integer idReceta,
        Integer idSucursal,
        List<MedicamentoReservaDTO> medicamentos
) {
}