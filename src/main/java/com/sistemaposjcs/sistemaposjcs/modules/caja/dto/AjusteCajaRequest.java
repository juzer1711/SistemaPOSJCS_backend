package com.sistemaposjcs.sistemaposjcs.modules.caja.dto;

import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.MetodoPago;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record AjusteCajaRequest(
        @Positive Long ventaId,
        @NotNull MetodoPago metodoPago,
        @NotNull @PositiveOrZero @Digits(integer = 36, fraction = 2) BigDecimal importeAjustado,
        @NotBlank @Size(max = 500) String motivo,
        Boolean impactoEfectivoFisico) {

    public boolean afectaEfectivoFisico() {
        return Boolean.TRUE.equals(impactoEfectivoFisico);
    }
}
