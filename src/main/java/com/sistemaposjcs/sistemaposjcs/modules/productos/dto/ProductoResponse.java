package com.sistemaposjcs.sistemaposjcs.modules.productos.dto;

import com.sistemaposjcs.sistemaposjcs.modules.productos.model.Producto;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.IVA;
import java.math.BigDecimal;

public record ProductoResponse(Long idProducto, String nombre, CategoriaResponse categoria,
        String codigoBarras, String codigoInterno, String descripcion, BigDecimal costo,
        BigDecimal precioventa, IVA iva, BigDecimal precioSinIva, Integer stockActual,
        Integer stockMinimo, Boolean estado, String unidadMedida, TratamientoIvaResponse tratamientoIva) {
    public record CategoriaResponse(Long id, String nombre) {}

    public static ProductoResponse from(Producto p) {
        return new ProductoResponse(p.getIdProducto(), p.getNombre(),
                new CategoriaResponse(p.getCategoria().getId(), p.getCategoria().getNombre()),
                p.getCodigoBarras(), p.getCodigoInterno(), p.getDescripcion(), p.getCosto(),
                p.getPrecioventa(), p.getIva(), p.getPrecioSinIva(), p.getStockActual(), p.getStockMinimo(),
                p.getEstado(), p.getUnidadMedida(), TratamientoIvaResponse.from(p.getTratamientoIva()));
    }

    public static ProductoResponse from(ProductoVista p) {
        return new ProductoResponse(p.getIdProducto(), p.getNombre(),
                new CategoriaResponse(p.getCategoria().getId(), p.getCategoria().getNombre()),
                p.getCodigoBarras(), p.getCodigoInterno(), p.getDescripcion(), p.getCosto(),
                p.getPrecioventa(), p.getIva(), p.getPrecioSinIva(), p.getStockActual(), p.getStockMinimo(),
                p.getEstado(), p.getUnidadMedida(), TratamientoIvaResponse.from(p.getTratamientoIva()));
    }
}
