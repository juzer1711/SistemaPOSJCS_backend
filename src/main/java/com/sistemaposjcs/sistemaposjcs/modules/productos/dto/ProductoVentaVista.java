package com.sistemaposjcs.sistemaposjcs.modules.productos.dto;

import com.sistemaposjcs.sistemaposjcs.modules.productos.model.IVA;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.TratamientoIva;
import java.math.BigDecimal;

/** Proyeccion cerrada del selector POS: no selecciona costo. */
public interface ProductoVentaVista {
    Long getIdProducto();
    String getNombre();
    String getCodigoInterno();
    String getCodigoBarras();
    BigDecimal getPrecioventa();
    BigDecimal getPrecioSinIva();
    Integer getStockActual();
    Integer getStockMinimo();
    IVA getIva();
    String getUnidadMedida();
    TratamientoVista getTratamientoIva();

    interface TratamientoVista {
        String getCodigo();
        String getDescripcion();
        TratamientoIva.Naturaleza getNaturaleza();
        BigDecimal getPorcentaje();
    }
}
