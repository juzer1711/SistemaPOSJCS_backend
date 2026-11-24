package com.sistemaposjcs.sistemaposjcs.modules.autorizacion.dto;

import java.util.List;

public record PermisoModuloResponse(
        String codigoModulo, boolean reglaConsulta, boolean reglaInsercion,
        boolean reglaActualizacion, boolean reglaReporte, boolean reglaDelete, List<String> acciones) {

    public PermisoModuloResponse(String codigoModulo, boolean consulta, boolean insercion,
            boolean actualizacion, boolean reporte, boolean delete) {
        this(codigoModulo, consulta, insercion, actualizacion, reporte, delete, null);
    }

    public static PermisoModuloResponse desdeAcciones(String modulo, List<String> acciones) {
        return new PermisoModuloResponse(modulo, acciones.contains("CONSULTA"), acciones.contains("INSERCION"),
                acciones.contains("ACTUALIZACION"), acciones.contains("REPORTE"), acciones.contains("DELETE"), acciones);
    }
}
