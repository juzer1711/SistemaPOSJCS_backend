package com.sistemaposjcs.sistemaposjcs.modules.productos.dto;

import java.math.BigDecimal;

/** Selector POS: sin costo, descripcion administrativa ni entidades JPA. */
public record ProductoVentaResponse(Long idProducto, String nombre, String codigoInterno,
        String codigoBarras, BigDecimal precioventa, BigDecimal precioSinIva,
        Integer stockActual, Integer stockMinimo, String unidadMedida, TratamientoIvaResponse tratamientoIva,
        BigDecimal ivaPorcentaje) {
    public static ProductoVentaResponse from(ProductoVentaVista p) {
        return new ProductoVentaResponse(p.getIdProducto(), p.getNombre(), p.getCodigoInterno(), p.getCodigoBarras(),
                p.getPrecioventa(), p.getPrecioSinIva(), p.getStockActual(), p.getStockMinimo(), p.getUnidadMedida(),
                TratamientoIvaResponse.from(p.getTratamientoIva()), p.getIva().getValue());
    }
}
