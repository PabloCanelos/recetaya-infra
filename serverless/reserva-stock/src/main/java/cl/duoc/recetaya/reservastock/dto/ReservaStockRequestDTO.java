package cl.duoc.recetaya.reservastock.dto;

public record ReservaStockRequestDTO(
        Integer idReceta,
        Integer idSucursal,
        Integer idMedicamento,
        Integer cantidad
) {
}
