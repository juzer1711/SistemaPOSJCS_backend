package com.sistemaposjcs.sistemaposjcs.modules.categorias.service;

import com.sistemaposjcs.sistemaposjcs.modules.categorias.model.Categoria;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.repository.CategoriaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.dto.*;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;
import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class CategoriaService {
    private final CategoriaRepository categorias;
    private final AuditoriaService auditoria;
    private final UsuarioAuthService identidad;

    public CategoriaService(CategoriaRepository categorias, AuditoriaService auditoria, UsuarioAuthService identidad) {
        this.categorias = categorias;
        this.auditoria = auditoria;
        this.identidad = identidad;
    }

    /** Lista pequena para selectores existentes; no cambia a una respuesta Page. */
    public List<CategoriaResponse> getCategorias() {
        return categorias.findAll(Sort.by("nombre", "id")).stream().map(CategoriaResponse::from).toList();
    }

    public CategoriaResponse getCategoriaById(Long id) {
        return CategoriaResponse.from(categorias.findById(id).orElseThrow(CategoriaService::noEncontrada));
    }

    public Page<CategoriaResponse> buscar(String search, Pageable pageable) {
        String value = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        if (value.length() > 150) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La busqueda no puede superar 150 caracteres");
        String pattern = "%" + value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        Specification<Categoria> filtro = (root, query, cb) -> value.isEmpty() ? cb.conjunction()
                : cb.like(cb.lower(root.get("nombre")), pattern, '\\');
        List<Sort.Order> orden = new ArrayList<>();
        for (Sort.Order order : pageable.getSort().isSorted() ? pageable.getSort() : Sort.by("nombre")) {
            if (!Set.of("id", "idCategoria", "nombre").contains(order.getProperty()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Campo de ordenamiento no permitido");
            orden.add(new Sort.Order(order.getDirection(), order.getProperty().equals("idCategoria") ? "id" : order.getProperty()));
        }
        if (orden.stream().noneMatch(o -> o.getProperty().equals("id"))) orden.add(Sort.Order.asc("id"));
        Pageable seguro = PageRequest.of(pageable.isPaged() ? pageable.getPageNumber() : 0,
                pageable.isPaged() ? Math.min(pageable.getPageSize(), 100) : 20, Sort.by(orden));
        return categorias.findAll(filtro, seguro).map(CategoriaResponse::from);
    }

    @Transactional
    public CategoriaResponse createCategoria(CategoriaRequest request) {
        String nombre = validarNombre(request);
        validarUnicidad(nombre, null);
        Categoria categoria = new Categoria();
        categoria.setNombre(nombre);
        Categoria saved = categorias.saveAndFlush(categoria);
        auditar("CREAR", saved);
        return CategoriaResponse.from(saved);
    }

    @Transactional
    public CategoriaResponse updateCategoria(Long id, CategoriaRequest request) {
        Categoria categoria = categorias.findByIdForUpdate(id).orElseThrow(CategoriaService::noEncontrada);
        String nombre = validarNombre(request);
        validarUnicidad(nombre, id);
        if (!Objects.equals(categoria.getNombre(), nombre)) {
            categoria.setNombre(nombre);
            categorias.saveAndFlush(categoria);
            auditar("ACTUALIZAR", categoria);
        }
        return CategoriaResponse.from(categoria);
    }

    private String validarNombre(CategoriaRequest request) {
        if (request.nombre() == null || request.nombre().isBlank() || request.nombre().length() > 255)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio y admite hasta 255 caracteres");
        return request.nombre().trim();
    }

    private void validarUnicidad(String nombre, Long id) {
        if (categorias.findByNombreNormalizado(nombre).filter(c -> !Objects.equals(c.getId(), id)).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una categoria con ese nombre");
    }

    private void auditar(String accion, Categoria categoria) {
        auditoria.registrar(identidad.getUsuarioLogueado(), "CATEGORIA", accion,
                "Categoria " + categoria.getId() + ". Nombre: " + categoria.getNombre() + ".");
    }

    private static ResponseStatusException noEncontrada() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoria no encontrada");
    }
}
