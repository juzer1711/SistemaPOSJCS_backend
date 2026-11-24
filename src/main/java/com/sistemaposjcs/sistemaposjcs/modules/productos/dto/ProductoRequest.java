package com.sistemaposjcs.sistemaposjcs.modules.productos.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.IVA;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** Solo campos editables; stock actual, ID, estado y base nunca se copian del cliente. */
@Getter @Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class ProductoRequest {
    @NotBlank @Size(max = 100)
    private String nombre;
    @Positive
    private Long categoriaId;
    @Valid
    private CategoriaReferencia categoria;
    @Size(max = 50)
    private String codigoInterno;
    @Pattern(regexp = "^\\s*(?:[0-9]{6,20})?\\s*$", message = "El codigo de barras debe contener entre 6 y 20 digitos")
    private String codigoBarras;
    @Size(max = 500)
    private String descripcion;
    @NotNull @Positive @Digits(integer = 17, fraction = 2)
    private BigDecimal costo;
    @JsonAlias("precioVentaConIva")
    @NotNull @Positive @Digits(integer = 17, fraction = 2)
    private BigDecimal precioventa;
    @Size(max = 30)
    private String tratamientoIvaCodigo;
    // Adaptador de los formularios anteriores; no identifica EXENTO/EXCLUIDO.
    private IVA iva;
    @PositiveOrZero
    private Integer stockMinimo;

    @AssertTrue(message = "Debes informar codigo interno, codigo de barras o ambos")
    @JsonIgnore
    public boolean isIdentificacionValida() {
        return codigoInterno != null && !codigoInterno.isBlank()
                || codigoBarras != null && !codigoBarras.isBlank();
    }

    @AssertTrue(message = "Selecciona una categoria existente y no envies referencias contradictorias")
    @JsonIgnore
    public boolean isCategoriaValida() {
        Long nested = categoria == null ? null : categoria.id();
        return (categoriaId != null || nested != null)
                && (categoriaId == null || nested == null || categoriaId.equals(nested));
    }

    public record CategoriaReferencia(@NotNull @Positive Long id) {}
}
