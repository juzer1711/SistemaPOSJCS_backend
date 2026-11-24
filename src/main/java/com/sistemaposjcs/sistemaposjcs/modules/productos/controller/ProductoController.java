package com.sistemaposjcs.sistemaposjcs.modules.productos.controller;

import com.sistemaposjcs.sistemaposjcs.modules.productos.dto.*;
import com.sistemaposjcs.sistemaposjcs.modules.productos.service.ProductoService;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.*;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoAccion;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/productos")
@ModuloProtegido("PRODUCTOS")
public class ProductoController {
    private final ProductoService productos;
    public ProductoController(ProductoService productos) { this.productos = productos; }

    @GetMapping
    public Page<ProductoResponse> activos(Pageable pageable) { return productos.getActiveProductos(pageable); }
    @GetMapping("/inactivos")
    public Page<ProductoResponse> inactivos(Pageable pageable) { return productos.getInactiveProductos(pageable); }
    @GetMapping("/search")
    public Page<ProductoResponse> buscar(Pageable pageable, @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoria, @RequestParam(required = false) Boolean estado) {
        return productos.searchProductos(pageable, search, categoria, estado);
    }
    @GetMapping("/{id}")
    public ProductoResponse obtener(@PathVariable Long id) { return productos.getProductoById(id); }
    @PostMapping
    public ResponseEntity<ProductoResponse> crear(@Valid @RequestBody ProductoRequest request) {
        // 200 se conserva para los consumidores actuales.
        return ResponseEntity.ok(productos.createProducto(request));
    }
    @PutMapping("/{id}")
    public ProductoResponse actualizar(@PathVariable Long id, @Valid @RequestBody ProductoRequest request) {
        return productos.updateProducto(id, request);
    }
    @DeleteMapping("/desactivar/{id}")
    @PermisoRequerido(PermisoAccion.ACTUALIZACION)
    public ResponseEntity<Void> desactivarLegacy(@PathVariable Long id) {
        productos.desactivarProducto(id);
        return ResponseEntity.noContent().build();
    }
    @PatchMapping("/desactivar/{id}")
    public ResponseEntity<Void> desactivar(@PathVariable Long id) {
        productos.desactivarProducto(id);
        return ResponseEntity.noContent().build();
    }
    @RequestMapping(value = "/activar/{id}", method = {RequestMethod.PUT, RequestMethod.PATCH})
    public ProductoResponse activar(@PathVariable Long id) { return productos.activarProducto(id); }
    @PatchMapping("/{id}/stock-minimo")
    public ProductoResponse minimo(@PathVariable Long id, @RequestParam Integer stockMinimo) {
        return productos.actualizarStockMinimo(id, stockMinimo);
    }
    @GetMapping("/tratamientos-iva")
    public List<TratamientoIvaResponse> tratamientos() { return productos.listarTratamientos(); }
    @GetMapping("/categorias")
    public List<ProductoResponse.CategoriaResponse> categorias() { return productos.listarCategorias(); }

    public record Opciones(List<ProductoResponse.CategoriaResponse> categorias, List<TratamientoIvaResponse> tratamientosIva) {}

    @GetMapping("/opciones/crear")
    @PermisoRequerido(PermisoAccion.INSERCION)
    public Opciones opcionesCrear() { return new Opciones(productos.listarCategorias(), productos.listarTratamientos()); }

    @GetMapping("/opciones/editar")
    @PermisoRequerido(PermisoAccion.ACTUALIZACION)
    public Opciones opcionesEditar() { return new Opciones(productos.listarCategorias(), productos.listarTratamientos()); }
}
