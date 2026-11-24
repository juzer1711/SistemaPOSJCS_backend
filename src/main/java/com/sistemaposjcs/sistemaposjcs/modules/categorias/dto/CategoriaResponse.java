package com.sistemaposjcs.sistemaposjcs.modules.categorias.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.model.Categoria;

public record CategoriaResponse(Long id, String nombre) {
    // Alias del listado legacy que consume el selector de Productos.
    @JsonProperty("idCategoria")
    public Long idCategoria() { return id; }

    public static CategoriaResponse from(Categoria categoria) {
        return new CategoriaResponse(categoria.getId(), categoria.getNombre());
    }
}
