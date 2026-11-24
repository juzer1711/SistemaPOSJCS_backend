package com.sistemaposjcs.sistemaposjcs.modules.caja.service;

import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;

import com.sistemaposjcs.sistemaposjcs.exception.ErrorDeNegocio;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.Caja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.CierreCajaResponse;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.ResultadoCierre;
import com.sistemaposjcs.sistemaposjcs.modules.caja.repository.CierresCajaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.service.AutorizacionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.sistemaposjcs.sistemaposjcs.modules.usuarios.model.Usuario;
import com.sistemaposjcs.sistemaposjcs.modules.usuarios.repository.UsuarioRepository;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.EstadoCaja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.repository.CajaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.caja.repository.CajaRepository.ImportesCaja;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.HashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import jakarta.persistence.criteria.Predicate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.math.RoundingMode;

import static com.sistemaposjcs.sistemaposjcs.specification.SpecificationUtils.nombreCompleto;

@Service
public class CajaService {

    private final CajaRepository cajaRepository;
    private final CierresCajaRepository cierres;
    private final UsuarioRepository userRepository;
    private final AuditoriaService auditoriaService;
    private final UsuarioAuthService usuarioAuthService;
    private final AutorizacionService autorizacion;

    public CajaService(
            CajaRepository cajaRepository,
            CierresCajaRepository cierres,
            UsuarioRepository userRepository,
            AuditoriaService auditoriaService,
            UsuarioAuthService usuarioAuthService,
            AutorizacionService autorizacion
    ) {
        this.cajaRepository = cajaRepository;
        this.cierres = cierres;
        this.userRepository = userRepository;
        this.auditoriaService = auditoriaService;
        this.usuarioAuthService = usuarioAuthService;
        this.autorizacion = autorizacion;
    }

    // Obtener caja por ID
    public Caja getCajaById(Long id) {
        return cajaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Caja no encontrada"));
    }

    // Obtener caja por ID usuario
    public Caja obtenerCajaActivaPorUsuario(Long idUsuario) {
        Long propietario = exigirCajaPropia(idUsuario);
        return cajaRepository.findByEstadoCajaAndUsuarioIdUsuario(EstadoCaja.ABIERTA, propietario)
                .orElseThrow(CajaService::cajaNoAbierta);
    }

    private static ErrorDeNegocio cajaNoAbierta() {
        return new ErrorDeNegocio(HttpStatus.NOT_FOUND, "CAJA_NO_ABIERTA", "No hay caja abierta");
    }

    public record ImportesEsperados(BigDecimal efectivo, BigDecimal transferencia) {}

    public Map<Long, ImportesEsperados> importesEsperados(List<Caja> cajas) {
        var idsSinConteo = cajas.stream()
                .filter(caja -> !caja.tieneConteoReal())
                .map(Caja::getIdCaja)
                .toList();
        Map<Long, ImportesCaja> importes = idsSinConteo.isEmpty() ? Map.of()
                : cajaRepository.importesPorCaja(idsSinConteo).stream()
                        .collect(Collectors.toMap(ImportesCaja::getIdCaja, Function.identity()));
        Map<Long, ImportesEsperados> esperados = new HashMap<>();
        for (Caja caja : cajas) {
            ImportesEsperados valores;
            if (caja.tieneConteoReal()) {
                valores = new ImportesEsperados(
                        caja.getEfectivoReal().subtract(caja.getDiferenciaEfectivo()),
                        caja.getTransferenciaReal().subtract(caja.getDiferenciaTransferencia()));
            } else {
                ImportesCaja importesCaja = importes.get(caja.getIdCaja());
                if (caja.getEstadoCaja() == EstadoCaja.CERRADA) {
                    valores = new ImportesEsperados(
                            caja.getMontoInicial().add(caja.getTotalEfectivo()).add(importesCaja.getSaldoMovimientos()),
                            caja.getTotalTransferencia());
                } else {
                    valores = calcularEsperados(caja, importesCaja);
                }
            }
            esperados.put(caja.getIdCaja(), valores);
        }
        return esperados;
    }

    private ImportesEsperados calcularEsperados(Caja caja, ImportesCaja importes) {
        return new ImportesEsperados(
                caja.getMontoInicial().add(importes.getVentasEfectivo()).add(importes.getSaldoMovimientos()),
                importes.getVentasTransferencia());
    }

    public ImportesEsperados recalcularSubtotales(Caja caja) {
        // El llamador conserva el bloqueo de caja hasta terminar la transacción.
        ImportesCaja importes = cajaRepository.importesPorCaja(List.of(caja.getIdCaja())).getFirst();
        caja.setTotalEfectivo(importes.getVentasEfectivo());
        caja.setTotalTransferencia(importes.getVentasTransferencia());
        caja.setTotalVentas(importes.getVentasEfectivo().add(importes.getVentasTransferencia()));
        return calcularEsperados(caja, importes);
    }

    public Map<Long, CierreCajaResponse> fotografias(List<Caja> cajas) {
        var ids = cajas.stream().filter(c -> c.getEstadoCaja() == EstadoCaja.CERRADA).map(Caja::getIdCaja).toList();
        return cierres.buscarTodos(ids).stream().collect(Collectors.toMap(CierreCajaResponse::idCaja, Function.identity()));
    }

    public Caja bloquearCaja(Long idCaja) {
        return cajaRepository.cajaParaActualizar(idCaja)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Caja no encontrada"));
    }

    public Optional<Caja> bloquearPropia(Long usuarioId, Long cajaActivaId) {
        if (cajaActivaId == null) {
            return cajaRepository.cajaPorUsuarioParaActualizar(usuarioId, EstadoCaja.ABIERTA);
        }
        Caja caja = cajaRepository.cajaPropiaParaActualizar(cajaActivaId, usuarioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Caja propia no encontrada"));
        exigirAbierta(caja);
        return Optional.of(caja);
    }

    public static void exigirAbierta(Caja caja) {
        if (caja.getEstadoCaja() == EstadoCaja.CERRADA) {
            throw new ErrorDeNegocio(HttpStatus.CONFLICT, "CAJA_CERRADA", "La caja ya está cerrada");
        }
    }

    private Long exigirCajaPropia(Long solicitado) {
        Long propio = usuarioAuthService.getUsuarioLogueado().getIdUsuario();
        if (solicitado != null && !propio.equals(solicitado)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes operar tu caja");
        }
        return propio;
    }

    private void validarImporte(BigDecimal valor, boolean permiteCero) {
        if (valor == null || valor.signum() < 0 || (!permiteCero && valor.signum() == 0)
                || valor.scale() > 2 || valor.precision() - valor.scale() > 36) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Monto inválido");
        }
    }

    // Listar cajas abiertas
    public Page<Caja> getCajasAbiertas(Pageable pageable) {
        return cajaRepository.findByEstadoCaja(pageable, EstadoCaja.ABIERTA);
    }
    // Listar cajas cerradas
    public Page<Caja> getCajasCerradas(Pageable pageable) {
        return cajaRepository.findByEstadoCaja(pageable, EstadoCaja.CERRADA);
    }

    // Abrir caja
    @Transactional
    public Caja abrirCaja(Long idUsuario, BigDecimal montoInicial) {
        Usuario operador = usuarioAuthService.getUsuarioLogueado();
        Long cajero = idUsuario == null ? operador.getIdUsuario() : idUsuario;
        autorizacion.exigirAccion(operador.getUsername(), "CAJAS",
                cajero.equals(operador.getIdUsuario()) ? "ABRIR_PROPIA" : "ABRIR_DELEGADA");
        validarImporte(montoInicial, false);
        Usuario usuario = userRepository.findByIdForUpdate(cajero)
                .filter(u -> Boolean.TRUE.equals(u.getEstado()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cajero activo no encontrado"));

        // Validar que el cajero no tenga otra caja abierta
        if (cajaRepository.existsByUsuarioIdUsuarioAndEstadoCaja(cajero, EstadoCaja.ABIERTA)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El cajero ya tiene una caja abierta");
        }

        Caja caja = new Caja();
        caja.setUsuario(usuario);
        caja.setMontoInicial(montoInicial);
        caja.setEstadoCaja(EstadoCaja.ABIERTA);
        caja.setFechaApertura(LocalDateTime.now());

        Caja cajaGuardada = cajaRepository.save(caja);

        try {

            Usuario usuarioLogueado = usuarioAuthService.getUsuarioLogueado();

            String descripcion =
                    "Caja #" + cajaGuardada.getIdCaja() + " abierta.\n" +
                    "Cajero: " + usuario.getNombreCompleto() + ".\n" +
                    "Monto inicial: $" + montoInicial.setScale(0, RoundingMode.HALF_UP) + ".";

            auditoriaService.registrar(
                    usuarioLogueado,
                    "CAJA",
                    "ABRIR",
                    descripcion
            );

        } catch (Exception e) {
            System.out.println("Error auditoría caja: " + e.getMessage());
        }

        return cajaGuardada;
    }

    @Transactional
    public Caja cerrarCaja(Long idUsuario, Long cajaActivaId, BigDecimal efectivoReal,
            BigDecimal transferenciaReal, String observacion) {
        Long propietario = exigirCajaPropia(idUsuario);
        validarImporte(efectivoReal, true);
        validarImporte(transferenciaReal, true);
        validarImporte(efectivoReal.add(transferenciaReal), true);
        Caja caja = bloquearPropia(propietario, cajaActivaId).orElseThrow(CajaService::cajaNoAbierta);
        guardarCierre(caja, efectivoReal, transferenciaReal, observacion);
        return caja;
    }

    private void guardarCierre(Caja caja, BigDecimal efectivoReal, BigDecimal transferenciaReal, String observacion) {
        observacion = observacion == null || observacion.isBlank() ? null : observacion.strip();
        if (observacion != null && observacion.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La observación admite hasta 500 caracteres");
        }

        ImportesEsperados esperados = recalcularSubtotales(caja);
        boolean conConteo = efectivoReal != null;
        BigDecimal diferenciaEfectivo = conConteo ? efectivoReal.subtract(esperados.efectivo()) : null;
        BigDecimal diferenciaTransferencia = conConteo ? transferenciaReal.subtract(esperados.transferencia()) : null;
        BigDecimal montoFinal = conConteo ? efectivoReal.add(transferenciaReal) : null;
        ResultadoCierre resultado = ResultadoCierre.CIERRE_SIN_CONTEO;
        if (conConteo) {
            resultado = diferenciaEfectivo.signum() == 0 && diferenciaTransferencia.signum() == 0
                    ? ResultadoCierre.CIERRE_OK : ResultadoCierre.CIERRE_CON_DIFERENCIA;
            if (resultado == ResultadoCierre.CIERRE_CON_DIFERENCIA && observacion == null) {
                throw new ErrorDeNegocio(HttpStatus.BAD_REQUEST, "OBSERVACION_CIERRE_REQUERIDA",
                        "Indica una observación para registrar las diferencias del cierre");
            }
        }

        Usuario autor = usuarioAuthService.getUsuarioLogueado();
        LocalDateTime ahora = LocalDateTime.now();
        caja.setFechaCierre(ahora);
        caja.setEstadoCaja(EstadoCaja.CERRADA);
        caja.setEfectivoReal(efectivoReal);
        caja.setTransferenciaReal(transferenciaReal);
        caja.setDiferenciaEfectivo(diferenciaEfectivo);
        caja.setDiferenciaTransferencia(diferenciaTransferencia);
        caja.setMontoFinal(conConteo ? montoFinal : BigDecimal.ZERO);

        cierres.insertar(new CierreCajaResponse(caja.getIdCaja(), autor.getIdUsuario(), ahora, observacion, resultado,
                esperados.efectivo(), esperados.transferencia(), efectivoReal, transferenciaReal,
                diferenciaEfectivo, diferenciaTransferencia, montoFinal));
        auditoriaService.registrar(autor, "CAJA", conConteo ? "CERRAR" : "CIERRE FORZADO",
                "Caja #%s cerrada. Resultado: %s. Fotografía: cierre #%s."
                        .formatted(caja.getIdCaja(), resultado, caja.getIdCaja()));
    }

    public Page<Caja> searchCajas(
        Pageable pageable,
        String search,
        Long idCaja,
        LocalDate fechaApertura,
        LocalDate fechaCierre,
        EstadoCaja estado
    ) {
        Specification<Caja> spec = buildSpec(search, idCaja, fechaApertura, fechaCierre, estado);
        return cajaRepository.findAll(spec, pageable);
    }

    public Specification<Caja> buildSpec(
        String search,
        Long idCaja,
        LocalDate fechaApertura,
        LocalDate fechaCierre,
        EstadoCaja estado
    ) {
        return (root, query, cb) -> {
                List<Predicate> predicates = new ArrayList<>();

                // búsqueda global (nombre o email)
                if (search != null && !search.isEmpty()) {
                    String like = "%" + search.toLowerCase().replace(" ", "") + "%";

                        Join<Caja, Usuario> usuario = root.join("usuario");
                        Expression<String> nombre = nombreCompleto(cb, usuario);

                        predicates.add(cb.like(nombre, like));
                    }

            if (estado != null) {
                    predicates.add(cb.equal(root.get("estadoCaja"), estado));
                }
            if (idCaja != null) {
                predicates.add(cb.equal(root.get("idCaja"), idCaja));
            }
            // fechas
            if (fechaApertura != null && fechaCierre != null) {
                predicates.add(cb.between(
                    root.get("fecha"),
                    fechaApertura.atStartOfDay(),
                    fechaCierre.atTime(23, 59)
                ));
            }
            // Si solo viene la de apertura, buscamos de ahí en adelante
            else if (fechaApertura != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("fechaApertura"), fechaApertura.atStartOfDay()));
            }
            // Si solo viene la de cierre, buscamos hasta ese día
            else if (fechaCierre != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("fechaApertura"), fechaCierre.atTime(23, 59, 59)));
            }

                return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Transactional
    public void cerrarCajaForzadoAdmin(Long idCaja, String observacion) {
        Caja caja = bloquearCaja(idCaja);
        exigirAbierta(caja);
        guardarCierre(caja, null, null, observacion);
    }
}
