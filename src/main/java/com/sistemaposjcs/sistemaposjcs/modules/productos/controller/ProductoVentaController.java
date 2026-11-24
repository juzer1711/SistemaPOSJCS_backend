package com.sistemaposjcs.sistemaposjcs.modules.productos.controller;

import com.sistemaposjcs.sistemaposjcs.modules.productos.dto.ProductoVentaResponse;
import com.sistemaposjcs.sistemaposjcs.modules.productos.service.ProductoService;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.*;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoAccion;
import org.springframework.data.domain.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/productos/para-venta")
@ModuloProtegido("VENTAS")
public class ProductoVentaController {
    private final ProductoService productos;
    public ProductoVentaController(ProductoService productos) { this.productos = productos; }

    @GetMapping
    @AccionRequerida("REGISTRAR")
    @PermisoRequerido(PermisoAccion.INSERCION)
    public Page<ProductoVentaResponse> buscar(Pageable pageable, @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoria) {
        return productos.buscarParaVenta(pageable, search, categoria);
    }
}
