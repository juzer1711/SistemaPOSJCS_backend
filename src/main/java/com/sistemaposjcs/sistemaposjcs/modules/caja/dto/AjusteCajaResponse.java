package com.sistemaposjcs.sistemaposjcs.modules.caja.dto;

import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.MetodoPago;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AjusteCajaResponse(
        Long idAjuste, Long idCaja, Long idVenta, Long idUsuario, LocalDateTime fecha, String motivo,
        BigDecimal importeAnterior, BigDecimal importeAjustado, MetodoPago metodoPago, boolean impactoEfectivoFisico) {
    public BigDecimal getDiferencia() {
        return importeAjustado.subtract(importeAnterior);
    }
}
