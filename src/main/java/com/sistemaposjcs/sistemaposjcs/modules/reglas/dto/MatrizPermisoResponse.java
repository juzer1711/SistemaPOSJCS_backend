package com.sistemaposjcs.sistemaposjcs.modules.reglas.dto;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.dto.AccionPermisoResponse;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.dto.PermisoModuloResponse;
import java.util.List;

public record MatrizPermisoResponse(
        Long idRegla, Long moduloId, String codigoModulo, String nombreModulo,
        boolean reglaConsulta, boolean reglaInsercion, boolean reglaActualizacion, boolean reglaReporte, boolean reglaDelete,
        List<AccionPermisoResponse> acciones) {

    public MatrizPermisoResponse(Long idRegla, Long moduloId, String codigoModulo, String nombreModulo,
            boolean consulta, boolean insercion, boolean actualizacion, boolean reporte, boolean delete) {
        this(idRegla, moduloId, codigoModulo, nombreModulo, consulta, insercion, actualizacion, reporte, delete, null);
    }

    public MatrizPermisoResponse conAcciones(List<AccionPermisoResponse> disponibles) {
        var permitidas = PermisoModuloResponse.desdeAcciones(codigoModulo, disponibles.stream()
                .filter(AccionPermisoResponse::concedida).map(AccionPermisoResponse::codigo).toList());
        return new MatrizPermisoResponse(idRegla, moduloId, codigoModulo, nombreModulo, permitidas.reglaConsulta(),
                permitidas.reglaInsercion(), permitidas.reglaActualizacion(), permitidas.reglaReporte(),
                permitidas.reglaDelete(), disponibles);
    }
}
