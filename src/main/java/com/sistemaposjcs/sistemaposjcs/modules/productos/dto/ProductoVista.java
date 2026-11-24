package com.sistemaposjcs.sistemaposjcs.modules.productos.dto;

import java.math.BigDecimal;

public interface ProductoVista extends ProductoVentaVista {
    CategoriaVista getCategoria();
    String getDescripcion();
    BigDecimal getCosto();
    Boolean getEstado();

    interface CategoriaVista {
        Long getId();
        String getNombre();
    }
}
