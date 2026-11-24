package com.sistemaposjcs.sistemaposjcs.modules.categorias.controller;

import com.sistemaposjcs.sistemaposjcs.modules.categorias.dto.*;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.service.CategoriaService;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.ModuloProtegido;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/categorias")
@ModuloProtegido("PRODUCTOS")
public class CategoriaController {
    private final CategoriaService categorias;
    public CategoriaController(CategoriaService categorias) { this.categorias = categorias; }

    @GetMapping
    public List<CategoriaResponse> listar() { return categorias.getCategorias(); }

    @GetMapping("/search")
    public Page<CategoriaResponse> buscar(@RequestParam(required = false) String search, Pageable pageable) {
        return categorias.buscar(search, pageable);
    }

    @GetMapping("/{id}")
    public CategoriaResponse obtener(@PathVariable Long id) { return categorias.getCategoriaById(id); }

    @PostMapping
    public CategoriaResponse crear(@Valid @RequestBody CategoriaRequest request) { return categorias.createCategoria(request); }

    @PutMapping("/{id}")
    public CategoriaResponse actualizar(@PathVariable Long id, @Valid @RequestBody CategoriaRequest request) {
        return categorias.updateCategoria(id, request);
    }
}
