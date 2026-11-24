package com.sistemaposjcs.sistemaposjcs.modules.reglas.dto;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoAccion;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record PermisoCambioRequest(
        @NotNull @Positive Long usuarioId,
        @NotNull @Positive Long moduloId,
        @NotNull @Pattern(regexp = "[A-Z][A-Z0-9_]{0,59}") String accion,
        @NotNull Boolean valor) {
    public PermisoCambioRequest(Long usuarioId,Long moduloId,PermisoAccion accion,Boolean valor) {
        this(usuarioId, moduloId, accion == null ? null : accion.name(), valor);
    }
}
