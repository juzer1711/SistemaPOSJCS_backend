package com.sistemaposjcs.sistemaposjcs.modules.productos.service;

import com.sistemaposjcs.sistemaposjcs.modules.categorias.model.Categoria;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.repository.CategoriaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.*;
import com.sistemaposjcs.sistemaposjcs.modules.productos.dto.*;
import com.sistemaposjcs.sistemaposjcs.modules.productos.repository.*;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;
import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Consumer;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ProductoService {
    private static final Set<String> SORT_FIELDS = Set.of("idProducto", "nombre", "categoria",
            "codigoBarras", "codigoInterno", "descripcion", "costo", "precioventa", "precioVentaConIva",
            "precioSinIva", "stockActual", "stockMinimo", "estado");
    private final ProductoRepository productos;
    private final CategoriaRepository categorias;
    private final TratamientoIvaRepository tratamientos;
    private final AuditoriaService auditoria;
    private final UsuarioAuthService identidad;

    public ProductoService(ProductoRepository productos, CategoriaRepository categorias,
            TratamientoIvaRepository tratamientos, AuditoriaService auditoria, UsuarioAuthService identidad) {
        this.productos = productos;
        this.categorias = categorias;
        this.tratamientos = tratamientos;
        this.auditoria = auditoria;
        this.identidad = identidad;
    }

    public ProductoResponse getProductoById(Long id) {
        return ProductoResponse.from(productos.findDetalleByIdProducto(id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Producto no encontrado")));
    }

    public Page<ProductoResponse> getActiveProductos(Pageable pageable) {
        return searchProductos(pageable, null, null, true);
    }

    public Page<ProductoResponse> getInactiveProductos(Pageable pageable) {
        return searchProductos(pageable, null, null, false);
    }

    public Page<ProductoResponse> searchProductos(Pageable pageable, String search, Long categoria, Boolean estado) {
        Pageable normalizado = limitarPageable(pageable);
        return productos.findBy(buildSpec(search, categoria, estado),
                query -> query.as(ProductoVista.class).page(normalizado))
                .map(ProductoResponse::from);
    }

    public Page<ProductoVentaResponse> buscarParaVenta(Pageable pageable, String search, Long categoria) {
        Pageable normalizado = limitarPageable(pageable);
        return productos.findBy(buildSpec(search, categoria, true),
                query -> query.as(ProductoVentaVista.class).page(normalizado)).map(ProductoVentaResponse::from);
    }

    public List<TratamientoIvaResponse> listarTratamientos() {
        return tratamientos.findByActivoTrueOrderByCodigoAsc().stream().map(TratamientoIvaResponse::from).toList();
    }

    public List<ProductoResponse.CategoriaResponse> listarCategorias() {
        return categorias.findAll(Sort.by("nombre", "id")).stream()
                .map(c -> new ProductoResponse.CategoriaResponse(c.getId(), c.getNombre())).toList();
    }

    @Transactional
    public ProductoResponse createProducto(ProductoRequest request) {
        validarUnicidad(request, null);
        Producto producto = new Producto();
        producto.setEstado(true);
        producto.setStockActual(0);
        producto.setStockMinimo(request.getStockMinimo() == null ? 0 : request.getStockMinimo());
        aplicarDatos(producto, request, true);
        Producto saved = productos.saveAndFlush(producto);
        auditar("CREAR", saved, "Producto creado");
        return ProductoResponse.from(saved);
    }

    @Transactional
    public ProductoResponse updateProducto(Long id, ProductoRequest request) {
        Producto producto = obtenerParaActualizar(id);
        validarUnicidad(request, id);
        ProductoResponse anterior = ProductoResponse.from(producto);
        aplicarDatos(producto, request, false);
        Producto saved = productos.saveAndFlush(producto);
        List<String> cambios = camposModificados(anterior, ProductoResponse.from(saved));
        if (!cambios.isEmpty()) auditar("ACTUALIZAR", saved, "Campos actualizados: " + String.join(", ", cambios));
        return ProductoResponse.from(saved);
    }

    @Transactional
    public void desactivarProducto(Long id) { cambiarEstado(id, false); }

    @Transactional
    public ProductoResponse activarProducto(Long id) { return cambiarEstado(id, true); }

    private ProductoResponse cambiarEstado(Long id, boolean estado) {
        Producto p = obtenerParaActualizar(id);
        if (!Objects.equals(p.getEstado(), estado)) {
            p.setEstado(estado);
            productos.saveAndFlush(p);
            auditar(estado ? "ACTIVAR" : "DESACTIVAR", p, "Estado del producto actualizado");
        }
        return ProductoResponse.from(p);
    }

    @Transactional
    public ProductoResponse actualizarStockMinimo(Long id, Integer minimo) {
        if (minimo == null || minimo < 0) throw error(HttpStatus.BAD_REQUEST, "El stock minimo no puede ser negativo");
        Producto p = obtenerParaActualizar(id);
        if (!Objects.equals(p.getStockMinimo(), minimo)) {
            p.setStockMinimo(minimo);
            productos.saveAndFlush(p);
            auditar("ACTUALIZAR STOCK MINIMO", p, "Stock minimo actualizado");
        }
        return ProductoResponse.from(p);
    }

    private Producto obtenerParaActualizar(Long id) {
        return productos.findByIdForUpdate(id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Producto no encontrado"));
    }

    private void aplicarDatos(Producto p, ProductoRequest r, boolean nuevo) {
        Long categoriaId = r.getCategoriaId() != null ? r.getCategoriaId()
                : r.getCategoria() == null ? null : r.getCategoria().id();
        if (categoriaId == null) throw error(HttpStatus.BAD_REQUEST, "Selecciona una categoria");
        Categoria categoria = categorias.findById(categoriaId)
                .orElseThrow(() -> error(HttpStatus.BAD_REQUEST, "La categoria seleccionada no existe"));
        String interno = normalizar(r.getCodigoInterno());
        String barras = normalizar(r.getCodigoBarras());
        // Un formulario legacy que no conoce codigoInterno no debe borrarlo.
        if (!nuevo && r.getCodigoInterno() == null) interno = p.getCodigoInterno();
        if (interno == null && barras == null) throw error(HttpStatus.BAD_REQUEST, "Debes informar al menos un codigo");
        p.setNombre(r.getNombre().trim());
        p.setCategoria(categoria);
        p.setCodigoInterno(interno);
        p.setCodigoBarras(barras);
        p.setDescripcion(Objects.requireNonNullElse(normalizar(r.getDescripcion()), ""));
        p.setCosto(r.getCosto().setScale(2, RoundingMode.UNNECESSARY));
        p.setPrecioventa(r.getPrecioventa().setScale(2, RoundingMode.UNNECESSARY));
        aplicarTratamiento(p, r, nuevo);
        BigDecimal fraccion = p.getTratamientoIva() == null ? p.getIva().getValue() : p.getTratamientoIva().fraccion();
        // Se conserva el redondeo unitario legacy hasta la integracion con Ventas.
        p.setPrecioSinIva(p.getPrecioventa().divide(BigDecimal.ONE.add(fraccion), 2, RoundingMode.HALF_UP));
    }

    private void aplicarTratamiento(Producto p, ProductoRequest r, boolean nuevo) {
        String codigo = normalizar(r.getTratamientoIvaCodigo());
        if (codigo == null && !nuevo && p.getTratamientoIva() != null
                && (r.getIva() == null || r.getIva() == p.getIva())) {
            return; // Una tarifa retirada se puede conservar, pero no asignar nuevamente.
        }
        if (codigo == null && r.getIva() != null) {
            codigo = switch (r.getIva()) {
                case IVA_19 -> "GRAVADO_19";
                case IVA_5 -> "GRAVADO_5";
                case IVA_0 -> null;
            };
        }
        if (codigo == null) {
            if (!nuevo && p.getTratamientoIva() == null && p.getIva() == IVA.IVA_0
                    && (r.getIva() == null || r.getIva() == IVA.IVA_0)) return;
            throw error(HttpStatus.BAD_REQUEST, "Selecciona tratamientoIvaCodigo; IVA_0 no distingue exento de excluido");
        }
        TratamientoIva tratamiento = tratamientos.findById(codigo)
                .orElseThrow(() -> error(HttpStatus.BAD_REQUEST, "Tratamiento de IVA no disponible; verifica el catalogo"));
        if (!tratamiento.isActivo()) throw error(HttpStatus.BAD_REQUEST, "El tratamiento de IVA esta inactivo");
        IVA compatible = switch (tratamiento.getCodigo()) {
            case "GRAVADO_19" -> IVA.IVA_19;
            case "GRAVADO_5" -> IVA.IVA_5;
            case "EXENTO_0", "EXCLUIDO" -> IVA.IVA_0;
            default -> throw error(HttpStatus.BAD_REQUEST, "Tratamiento no soportado por el POS actual");
        };
        if (r.getIva() != null && r.getIva() != compatible)
            throw error(HttpStatus.BAD_REQUEST, "iva y tratamientoIvaCodigo son contradictorios");
        p.setTratamientoIva(tratamiento);
        p.setIva(compatible); // Espejo transitorio para consumidores legacy, no entrada fiscal independiente.
    }

    private void validarUnicidad(ProductoRequest r, Long id) {
        String interno = normalizar(r.getCodigoInterno());
        String barras = normalizar(r.getCodigoBarras());
        if (interno != null && productos.findByCodigoInterno(interno)
                .filter(p -> !Objects.equals(p.getIdProducto(), id)).isPresent())
            throw error(HttpStatus.CONFLICT, "El codigo interno ya pertenece a otro producto");
        if (barras != null && productos.findByCodigoBarras(barras)
                .filter(p -> !Objects.equals(p.getIdProducto(), id)).isPresent())
            throw error(HttpStatus.CONFLICT, "El codigo de barras ya pertenece a otro producto");
    }

    private void auditar(String accion, Producto p, String descripcion) {
        auditoria.registrar(identidad.getUsuarioLogueado(), "PRODUCTO", accion,
                descripcion + ". ID: " + p.getIdProducto() + ".");
    }

    private List<String> camposModificados(ProductoResponse anterior, ProductoResponse actual) {
        List<String> campos = new ArrayList<>();
        if (!Objects.equals(anterior.nombre(), actual.nombre())) campos.add("nombre");
        if (!Objects.equals(anterior.categoria(), actual.categoria())) campos.add("categoria");
        if (!Objects.equals(anterior.codigoInterno(), actual.codigoInterno())) campos.add("codigoInterno");
        if (!Objects.equals(anterior.codigoBarras(), actual.codigoBarras())) campos.add("codigoBarras");
        if (!Objects.equals(anterior.descripcion(), actual.descripcion())) campos.add("descripcion");
        if (anterior.costo().compareTo(actual.costo()) != 0) campos.add("costo");
        if (anterior.precioventa().compareTo(actual.precioventa()) != 0) campos.add("precioVentaConIva");
        if (anterior.iva() != actual.iva() || !Objects.equals(anterior.tratamientoIva(), actual.tratamientoIva()))
            campos.add("tratamientoIva");
        return campos;
    }

    public Pageable limitarPageable(Pageable pageable) {
        List<Sort.Order> orders = new ArrayList<>();
        Sort sort = pageable.isPaged() && pageable.getSort().isSorted() ? pageable.getSort() : Sort.by("nombre");
        for (Sort.Order order : sort) {
            String name = order.getProperty();
            if (!SORT_FIELDS.contains(name)) throw error(HttpStatus.BAD_REQUEST, "Campo de ordenamiento no permitido: " + name);
            String property = switch (name) {
                case "categoria" -> "categoria.nombre";
                case "precioVentaConIva" -> "precioventa";
                default -> name;
            };
            orders.add(new Sort.Order(order.getDirection(), property));
        }
        if (orders.stream().noneMatch(o -> o.getProperty().equals("idProducto"))) orders.add(Sort.Order.asc("idProducto"));
        return PageRequest.of(pageable.isPaged() ? pageable.getPageNumber() : 0,
                pageable.isPaged() ? Math.min(pageable.getPageSize(), 100) : 20, Sort.by(orders));
    }

    public Specification<Producto> buildSpec(String search, Long categoria, Boolean estado) {
        String value = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        if (value.length() > 150) throw error(HttpStatus.BAD_REQUEST, "La busqueda no puede superar 150 caracteres");
        if (categoria != null && categoria <= 0) throw error(HttpStatus.BAD_REQUEST, "Categoria invalida");
        String pattern = "%" + value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!value.isBlank()) predicates.add(cb.or(
                    cb.like(cb.lower(root.get("nombre")), pattern, '\\'),
                    cb.like(cb.lower(root.get("descripcion")), pattern, '\\'),
                    cb.like(cb.lower(root.get("codigoInterno")), pattern, '\\'),
                    cb.like(cb.lower(root.get("codigoBarras")), pattern, '\\')));
            if (categoria != null) predicates.add(cb.equal(root.get("categoria").get("id"), categoria));
            if (estado != null) predicates.add(cb.equal(root.get("estado"), estado));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Exportacion acotada por ID: sin findAll en memoria ni COUNT por lote. */
    public void recorrerProductos(String search, Long categoria, Boolean estado, Consumer<ProductoResponse> consumer) {
        Specification<Producto> filtro = buildSpec(search, categoria, estado);
        KeysetScrollPosition position = ScrollPosition.keyset();
        Window<ProductoVista> ventana;
        do {
            KeysetScrollPosition actual = position;
            ventana = productos.findBy(filtro, query -> query.as(ProductoVista.class)
                    .sortBy(Sort.by("idProducto")).limit(500).scroll(actual));
            ventana.forEach(value -> consumer.accept(ProductoResponse.from(value)));
            if (!ventana.isEmpty()) position = (KeysetScrollPosition) ventana.positionAt(ventana.size() - 1);
        } while (ventana.hasNext());
    }

    private static String normalizar(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
