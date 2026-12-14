package com.sistemaposjcs.sistemaposjcs.modules.ventas.service;

import com.sistemaposjcs.sistemaposjcs.modules.caja.service.CajaService;
import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;
import com.sistemaposjcs.sistemaposjcs.service.InventarioService;

import com.sistemaposjcs.sistemaposjcs.exception.ErrorDeNegocio;

import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.Venta;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.MetodoPago;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.TipoComprador;
import com.sistemaposjcs.sistemaposjcs.model.Cliente;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.ItemFactura;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.Producto;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.dto.VentaCajaDTO;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.Caja;
import com.sistemaposjcs.sistemaposjcs.modules.usuarios.model.Usuario;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.repository.VentaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.clientes.repository.ClienteRepository;
import com.sistemaposjcs.sistemaposjcs.modules.productos.repository.ProductoRepository;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import java.util.List;
import jakarta.persistence.criteria.Predicate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.math.RoundingMode;

@Service
public class VentaService {
    private final VentaRepository ventaRepository;
    private final ClienteRepository clienteRepository;
    private final ProductoRepository productoRepository;
    private final CajaService cajas;
    private final InventarioService inventarioService;
    private final UsuarioAuthService usuarioAuthService;
    private final AuditoriaService auditoriaService;


    public VentaService(
            VentaRepository ventaRepository,
            ClienteRepository clienteRepository,
            ProductoRepository productoRepository,
            CajaService cajas,
            InventarioService inventarioService,
            UsuarioAuthService usuarioAuthService,
            AuditoriaService auditoriaService
    ) {
        this.ventaRepository = ventaRepository;
        this.clienteRepository = clienteRepository;
        this.productoRepository = productoRepository;
        this.cajas = cajas;
        this.inventarioService = inventarioService;
        this.usuarioAuthService = usuarioAuthService;
        this.auditoriaService = auditoriaService;
    }
    
    // ✅ Obtener venta por ID
    public Venta getVentaById(Long id) {
        return ventaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Venta no encontrada"));
    }

    public Page<Venta> getActiveVentas(Pageable pageable){
        return ventaRepository.findByEstadoTrue(pageable);
    }

    public Page<Venta> getInactiveVentas(Pageable pageable){
        return ventaRepository.findByEstadoFalse(pageable);
    }

// Crear Venta
@Transactional
public Venta createVenta(Venta venta, Long cajaActivaId) {

    if (venta.getEstado() == null) {
    venta.setEstado(true);
    }

    // 🔥 Obtener usuario real
    Usuario usuario = usuarioAuthService.getUsuarioLogueado();

    venta.setUsuario(usuario);

    // 🔥 Buscar caja abierta del usuario
    Caja caja = cajas.bloquearPropia(usuario.getIdUsuario(), cajaActivaId)
            .orElseThrow(() -> new ErrorDeNegocio(
                    HttpStatus.CONFLICT, "CAJA_REQUERIDA", "Debes abrir una caja antes de registrar la venta"));

    venta.setCaja(caja);

    if (venta.getTipoComprador() == null) {
        venta.setTipoComprador(venta.getCliente() == null
                ? TipoComprador.CONSUMIDOR_FINAL : TipoComprador.CLIENTE_REGISTRADO);
    }
    if (venta.getTipoComprador() == TipoComprador.CLIENTE_REGISTRADO) {
        if (venta.getCliente() == null || venta.getCliente().getIdCliente() == null) {
            throw new ErrorDeNegocio(HttpStatus.BAD_REQUEST, "CLIENTE_REQUERIDO",
                    "Debes seleccionar un cliente registrado");
        }
        Cliente clienteReal = clienteRepository.findById(venta.getCliente().getIdCliente())
                .filter(c -> Boolean.TRUE.equals(c.getEstado()))
                .orElseThrow(() -> new ErrorDeNegocio(HttpStatus.NOT_FOUND, "CLIENTE_NO_DISPONIBLE",
                        "El cliente no existe o está inactivo"));
        venta.setCliente(clienteReal);
    } else {
        venta.setCliente(null);
    }

    if (venta.getItems() == null || venta.getItems().isEmpty()) {
        throw new RuntimeException("La venta debe contener al menos un item");
    }


    BigDecimal totalVenta = BigDecimal.ZERO;
    BigDecimal totalIVA = BigDecimal.ZERO;
    BigDecimal totalSinIVA = BigDecimal.ZERO;

    for (ItemFactura item : venta.getItems()) {

        // Buscar producto real
        Producto producto = productoRepository.findById(
                item.getProducto().getIdProducto()
        ).orElseThrow(() -> new RuntimeException("Producto no encontrado"));

        // Precio final (incluye IVA)
        BigDecimal precioFinal = producto.getPrecioventa();
        item.setPrecioUnitario(precioFinal);

        // Precio sin IVA
        BigDecimal precioSinIVA = producto.getPrecioSinIva();

        // IVA unitario = (precioConIVA - precioSinIVA)
        BigDecimal ivaUnitario = precioFinal.subtract(precioSinIVA);

        // Subtotal final (con IVA)
        BigDecimal subtotal = precioFinal.multiply(BigDecimal.valueOf(item.getCantidad()));
        item.setSubtotal(subtotal);

        // IVA total de este Item
        BigDecimal valorIVA = ivaUnitario.multiply(BigDecimal.valueOf(item.getCantidad()));
        item.setValorIVA(valorIVA);

        // Guardar el porcentaje de IVA
        item.setIvaPorcentaje(producto.getIva().getValue());

        // Acumular
        totalIVA = totalIVA.add(valorIVA);
        totalVenta = totalVenta.add(subtotal);
        totalSinIVA = totalSinIVA.add(
        precioSinIVA.multiply(BigDecimal.valueOf(item.getCantidad()))
);

        // Enlazar entidades
        item.setVenta(venta);
        item.setProducto(producto);
    }
    venta.setTotalIVA(totalIVA);
    venta.setTotal(totalVenta);
    venta.setTotalSinIVA(totalSinIVA);

    if (venta.getMetodoPago() == MetodoPago.EFECTIVO) {
        if (venta.getMontoRecibido() == null) {
            throw new RuntimeException("Debe enviar el monto recibido para pagos en efectivo.");
        }
        if (venta.getMontoRecibido().compareTo(totalVenta) < 0) {
            throw new RuntimeException("El monto recibido es insuficiente.");
        }
        venta.setCambio(venta.getMontoRecibido().subtract(totalVenta));
    }

    // 🔥 Actualizar totales de la caja
    caja.setTotalVentas(
            caja.getTotalVentas().add(totalVenta)
    );

    if (venta.getMetodoPago() == MetodoPago.EFECTIVO) {

        caja.setTotalEfectivo(
                caja.getTotalEfectivo().add(totalVenta)
        );

    } else if (venta.getMetodoPago() == MetodoPago.TRANSFERENCIA) {

        caja.setTotalTransferencia(
                caja.getTotalTransferencia().add(totalVenta)
        );
    }
    Venta ventaGuardada = ventaRepository.save(venta);

    // 🔥 Descontar inventario
    for (ItemFactura item : ventaGuardada.getItems()) {

    inventarioService.registrarVenta(
        item.getProducto().getIdProducto(),
        item.getCantidad(),
        "Venta ID: " + ventaGuardada.getIdVenta()
    );
    }

    try {

        int cantidadProductos = ventaGuardada.getItems().stream()
                .mapToInt(item -> item.getCantidad())
                .sum();

        String descripcion =
                "Venta #" + ventaGuardada.getIdVenta() + " registrada.\n" +
                "Cliente: " + (ventaGuardada.getCliente() == null
                        ? "Consumidor final" : ventaGuardada.getCliente().getNombreCompleto()) + ".\n" +
                "Productos: " + cantidadProductos + ".\n" +
                "Total: $" + ventaGuardada.getTotal().setScale(0, java.math.RoundingMode.HALF_UP) + ".\n" +
                "Método de pago: " + ventaGuardada.getMetodoPago() + ".";

        auditoriaService.registrar(
                usuario,
                "VENTA",
                "CREAR",
                descripcion
        );

    } catch (Exception e) {
        System.out.println("Error auditoría venta: " + e.getMessage());
    }

    return ventaGuardada;
}

    @Transactional
    public void desactivarVenta(Long id) {
        cambiarEstado(id, false);
    }

    @Transactional
    public Venta activarVenta(Long id) {
        return cambiarEstado(id, true);
    }

    private Venta cambiarEstado(Long id, boolean activa) {
        Venta venta = ventaEnCajaAbierta(id);
        if (Boolean.TRUE.equals(venta.getEstado()) == activa) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    activa ? "La venta ya está activa" : "La venta ya está desactivada");
        }
        venta.setEstado(activa);
        ventaRepository.saveAndFlush(venta);
        cajas.recalcularSubtotales(venta.getCaja());
        auditoriaService.registrar(usuarioAuthService.getUsuarioLogueado(), "VENTA", activa ? "ACTIVAR" : "DESACTIVAR",
                "Venta #%s, caja #%s, importe %s, estado: %s."
                        .formatted(id, venta.getCaja().getIdCaja(), venta.getTotal(), activa ? "activa" : "inactiva"));
        return venta;
    }

    @Transactional
    public Venta cambiarMetodoPago(Long id, MetodoPago nuevoMetodo) {
        Venta venta = ventaEnCajaAbierta(id);
        MetodoPago anterior = venta.getMetodoPago();
        if (anterior == nuevoMetodo) return venta;

        venta.setMetodoPago(nuevoMetodo);
        ventaRepository.saveAndFlush(venta);
        cajas.recalcularSubtotales(venta.getCaja());
        auditoriaService.registrar(usuarioAuthService.getUsuarioLogueado(), "VENTA", "CAMBIAR METODO DE PAGO",
                "Venta #%s, caja #%s, importe %s, medio de pago %s → %s."
                        .formatted(id, venta.getCaja().getIdCaja(), venta.getTotal(), anterior, nuevoMetodo));
        return venta;
    }

    private Venta ventaEnCajaAbierta(Long id) {
        Long idCaja = ventaRepository.cajaDeVenta(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
        CajaService.exigirAbierta(cajas.bloquearCaja(idCaja));
        return getVentaById(id);
    }

    public Page<Venta> searchVentas(
    Pageable pageable,
    String search,
    String metodoPago,
    Boolean estado,
    Long idCaja,
    LocalDate fechaInicio,
    LocalDate fechaFin
) {
    Specification<Venta> spec = buildSpec(search, metodoPago, estado, idCaja, fechaInicio, fechaFin);
    return ventaRepository.findAll(spec, pageable);
}

public Specification<Venta> buildSpec(
    String search,
    String metodoPago,
    Boolean estado,
    Long idCaja,
    LocalDate fechaInicio,
    LocalDate fechaFin
) {
    return (root, query, cb) -> {

        List<Predicate> predicates = new ArrayList<>();

        // 🔍 búsqueda global
        if (search != null && !search.isEmpty()) {
            String searchLower = "%" + search.toLowerCase() + "%";

            // 1. Concatenación Nombre Cliente
            Join<Venta, Cliente> cliente = root.join("cliente", JoinType.LEFT);
            // NOTA: Aquí usa el nombre exacto de la variable en la clase Cliente
            Expression<String> nombreCompletoCliente = cb.concat(cb.lower(cliente.get("primerNombre")), " ");
            nombreCompletoCliente = cb.concat(nombreCompletoCliente, cb.lower(cb.coalesce(cliente.get("segundoNombre"), "")));
            nombreCompletoCliente = cb.concat(nombreCompletoCliente, " ");
            nombreCompletoCliente = cb.concat(nombreCompletoCliente, cb.lower(cliente.get("primerApellido")));
            nombreCompletoCliente = cb.concat(nombreCompletoCliente, " ");
            nombreCompletoCliente = cb.concat(nombreCompletoCliente, cb.lower(cb.coalesce(cliente.get("segundoApellido"), "")));

            // 2. Concatenación Nombre Cajero
            Join<Venta, Usuario> cajero = root.join("usuario"); 
            Expression<String> nombreCompletoCajero = cb.concat(cb.lower(cajero.get("primerNombre")), " ");
            nombreCompletoCajero = cb.concat(nombreCompletoCajero, cb.lower(cb.coalesce(cajero.get("segundoNombre"), "")));
            nombreCompletoCajero = cb.concat(nombreCompletoCajero, " ");
            nombreCompletoCajero = cb.concat(nombreCompletoCajero, cb.lower(cajero.get("primerApellido")));
            nombreCompletoCajero = cb.concat(nombreCompletoCajero, " ");
            nombreCompletoCajero = cb.concat(nombreCompletoCajero, cb.lower(cajero.get("segundoApellido")));

            // 3. Predicados
            predicates.add(cb.or(
                cb.like(nombreCompletoCliente, searchLower),
                cb.like(nombreCompletoCajero, searchLower),
                cb.like(cliente.get("documento"), "%" + search + "%")
            ));
        }

        // 💳 método pago
        if (metodoPago != null && !metodoPago.isEmpty()) {
            predicates.add(cb.equal(root.get("metodoPago"), metodoPago));
        }

        // 🟢 estado
        if (estado != null) {
            predicates.add(cb.equal(root.get("estado"), estado));
        }

        if (idCaja != null) {
                predicates.add(
                    cb.equal(root.get("caja").get("idCaja"), idCaja)
                );
        }

        // 📅 fechas
        if (fechaInicio != null && fechaFin != null) {
            predicates.add(cb.between(
                root.get("fecha"),
                fechaInicio.atStartOfDay(),
                fechaFin.atTime(23, 59)
            ));
        }
        // Si solo viene la de apertura, buscamos de ahí en adelante
        else if (fechaInicio != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("fechaInicio"), fechaInicio.atStartOfDay()));
        }
        // Si solo viene la de cierre, buscamos hasta ese día
        else if (fechaFin != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("fechaFin"), fechaFin.atTime(23, 59, 59)));
        }

        return cb.and(predicates.toArray(new Predicate[0]));
    };
}

public List<VentaCajaDTO> obtenerVentasPorCaja(Long idCaja) {

    List<Venta> ventas = ventaRepository.findByCajaIdCaja(idCaja);

    return ventas.stream()
            .map(v -> new VentaCajaDTO(
                    v.getIdVenta(),
                    v.getFecha(),
                    v.getMetodoPago().name(),
                    v.getTotal()
            ))
            .toList();
}
 
}
