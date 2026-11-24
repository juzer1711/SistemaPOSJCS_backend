package com.sistemaposjcs.sistemaposjcs.modules.productos.model;

import com.sistemaposjcs.sistemaposjcs.modules.categorias.model.Categoria;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;


@Entity
@Table(
    name = "productos",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_codigo_barras", columnNames = "codigo_barras"),
        @UniqueConstraint(name = "uk_producto_codigo_interno", columnNames = "codigo_interno")
    }   
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@DynamicUpdate
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_producto")
    private Long idProducto;

    @NotBlank(message = "El nombre del producto es obligatorio")
    @Size(max = 100, message = "El nombre no debe exceder 100 caracteres")
    @Column(nullable = false, length = 100)
    private String nombre;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @Pattern(
        regexp = "^[0-9]{6,20}$",
        message = "El codigo de barras debe contener solo números (6 a 20 dígitos)"
    )
    @Column(name = "codigo_barras", length = 20)
    private String codigoBarras;

    @Column(name = "codigo_interno", length = 50)
    private String codigoInterno;

    @Column(name = "unidad_medida", nullable = false, length = 10)
    private String unidadMedida = "UNIDAD";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tratamiento_iva_codigo")
    @JsonIgnore
    private TratamientoIva tratamientoIva;

    @Size(max = 500, message = "La descripcion no debe exceder 500 caracteres")
    @Column(nullable = false, length = 500)
    private String descripcion;


    @NotNull
    @Positive(message = "El costo debe ser mayor que cero")
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal costo;

    @NotNull
    @Positive(message = "El precio debe ser mayor que cero")
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal precioventa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IVA iva;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal precioSinIva;

    @PositiveOrZero
    @Column(nullable = false)
    private Integer stockActual;

    @PositiveOrZero
    @Column(nullable = false)
    private Integer stockMinimo;

    @Column(nullable = false)
    private Boolean estado;

}
