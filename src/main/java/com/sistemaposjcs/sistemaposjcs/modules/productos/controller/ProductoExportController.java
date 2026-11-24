package com.sistemaposjcs.sistemaposjcs.modules.productos.controller;

import com.sistemaposjcs.sistemaposjcs.modules.productos.service.ProductoExportService;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.*;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoAccion;
import java.io.IOException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/export/productos")
@ModuloProtegido("PRODUCTOS")
public class ProductoExportController {
    private final ProductoExportService exportacion;
    public ProductoExportController(ProductoExportService exportacion) { this.exportacion = exportacion; }

    @GetMapping("/excel")
    @PermisoRequerido(PermisoAccion.REPORTE)
    public ResponseEntity<byte[]> excel(@RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoria, @RequestParam(required = false) Boolean estado) throws IOException {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=productos.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(exportacion.excel(search, categoria, estado));
    }

    @GetMapping("/csv")
    @PermisoRequerido(PermisoAccion.REPORTE)
    public ResponseEntity<byte[]> csv(@RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoria, @RequestParam(required = false) Boolean estado) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=productos.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(exportacion.csv(search, categoria, estado));
    }
}
