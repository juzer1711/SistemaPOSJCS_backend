package com.sistemaposjcs.sistemaposjcs.modules.caja.dto;

import java.util.List;

public record ReporteCierreResponse(
        Long idCaja, CierreCajaResponse cierre, List<AjusteCajaResponse> ajustes,
        int page, int size, long totalElements) {}
