package com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model;

import java.time.OffsetDateTime;

public record PermisoUsuarioAccion(Long idPermiso, Long usuarioId, Long accionId, boolean concedida,
        OffsetDateTime fechaActualizacion) {}
