package com.sistemaposjcs.sistemaposjcs.modules.productos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** Catalogo controlado por migraciones: no modificar tarifas utilizadas. */
@Entity
@Table(name = "tratamientos_iva")
@Immutable
@Getter
@NoArgsConstructor
public class TratamientoIva {
    public enum Naturaleza { GRAVADO, EXENTO, EXCLUIDO }
    @Id @Column(length = 30)
    private String codigo;
    @Column(nullable = false, length = 100)
    private String descripcion;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 15)
    private Naturaleza naturaleza;
    // Porcentaje 19.00, no fraccion 0.19; excluido no tiene tarifa.
    @Column(precision = 5, scale = 2)
    private BigDecimal porcentaje;
    @Column(nullable = false)
    private boolean activo;

    public BigDecimal fraccion() {
        return getPorcentaje() == null ? BigDecimal.ZERO : getPorcentaje().movePointLeft(2);
    }
}
