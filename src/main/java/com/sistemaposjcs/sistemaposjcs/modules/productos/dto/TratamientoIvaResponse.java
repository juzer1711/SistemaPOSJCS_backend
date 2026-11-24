package com.sistemaposjcs.sistemaposjcs.modules.productos.dto;

import com.sistemaposjcs.sistemaposjcs.modules.productos.model.TratamientoIva;
import java.math.BigDecimal;

public record TratamientoIvaResponse(String codigo, String descripcion,
        TratamientoIva.Naturaleza naturaleza, BigDecimal porcentaje) {
    public static TratamientoIvaResponse from(TratamientoIva value) {
        return value == null ? null : new TratamientoIvaResponse(value.getCodigo(), value.getDescripcion(),
                value.getNaturaleza(), value.getPorcentaje());
    }

    public static TratamientoIvaResponse from(ProductoVentaVista.TratamientoVista value) {
        return value == null ? null : new TratamientoIvaResponse(value.getCodigo(), value.getDescripcion(),
                value.getNaturaleza(), value.getPorcentaje());
    }
}
