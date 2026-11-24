package com.sistemaposjcs.sistemaposjcs.modules.caja.service;

import com.sistemaposjcs.sistemaposjcs.exception.ErrorDeNegocio;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.Caja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.EstadoCaja;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.MetodoPago;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.AjusteCajaRequest;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.AjusteCajaResponse;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.CierreCajaResponse;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.ReporteCierreResponse;
import com.sistemaposjcs.sistemaposjcs.modules.caja.repository.AjustesCajaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.caja.repository.CierresCajaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.repository.VentaRepository;
import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CierresCajaService {
    private final CajaService cajas;
    private final CierresCajaRepository cierres;
    private final AjustesCajaRepository ajustes;
    private final VentaRepository ventas;
    private final UsuarioAuthService identidad;
    private final AuditoriaService auditoria;

    public CierresCajaService(CajaService cajas, CierresCajaRepository cierres, AjustesCajaRepository ajustes,
            VentaRepository ventas, UsuarioAuthService identidad, AuditoriaService auditoria) {
        this.cajas = cajas;
        this.cierres = cierres;
        this.ajustes = ajustes;
        this.ventas = ventas;
        this.identidad = identidad;
        this.auditoria = auditoria;
    }

    @Transactional(readOnly = true)
    public CierreCajaResponse consultar(Long idCaja) {
        exigirCerrada(cajas.getCajaById(idCaja));
        return cierres.buscar(idCaja).orElseThrow(() -> new ErrorDeNegocio(HttpStatus.NOT_FOUND,
                "CIERRE_HISTORICO_NO_DISPONIBLE", "Esta caja cerró antes de registrar la fotografía del cierre"));
    }

    @Transactional(readOnly = true)
    public ReporteCierreResponse reportar(Long idCaja, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación inválida");
        }
        exigirCerrada(cajas.getCajaById(idCaja));
        return new ReporteCierreResponse(idCaja, cierres.buscar(idCaja).orElse(null),
                ajustes.listar(idCaja, (long) page * size, size), page, size, ajustes.contar(idCaja));
    }

    @Transactional
    public AjusteCajaResponse registrarAjuste(Long idCaja, AjusteCajaRequest solicitud) {
        if (solicitud.afectaEfectivoFisico() && solicitud.metodoPago() != MetodoPago.EFECTIVO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El impacto físico requiere el medio EFECTIVO");
        }
        Caja caja = cajas.bloquearCaja(idCaja);
        exigirCerrada(caja);
        BigDecimal base = importeOriginal(caja, solicitud.ventaId(), solicitud.metodoPago());
        BigDecimal anterior = ajustes.ultimoImporte(idCaja, solicitud.ventaId(), solicitud.metodoPago()).orElse(base);
        if (anterior.compareTo(solicitud.importeAjustado()) == 0) {
            throw new ErrorDeNegocio(HttpStatus.CONFLICT, "AJUSTE_SIN_CAMBIO", "El importe ajustado coincide con el vigente");
        }
        var autor = identidad.getUsuarioLogueado();
        var respuesta = ajustes.insertar(new AjusteCajaResponse(null, idCaja, solicitud.ventaId(), autor.getIdUsuario(),
                LocalDateTime.now(), solicitud.motivo().strip(), anterior, solicitud.importeAjustado(),
                solicitud.metodoPago(), solicitud.afectaEfectivoFisico()));
        auditoria.registrar(autor, "VENTA", "AJUSTAR_CERRADA",
                "Ajuste #%s, caja #%s, venta %s, medio %s, importe %s → %s, efectivo físico: %s."
                        .formatted(respuesta.idAjuste(), idCaja, respuesta.idVenta(), respuesta.metodoPago(),
                                anterior, respuesta.importeAjustado(), respuesta.impactoEfectivoFisico()));
        return respuesta;
    }

    private BigDecimal importeOriginal(Caja caja, Long ventaId, MetodoPago metodo) {
        if (ventaId != null) {
            var venta = ventas.findById(ventaId).filter(v -> caja.getIdCaja().equals(v.getCaja().getIdCaja()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada en esta caja"));
            return Boolean.TRUE.equals(venta.getEstado()) && metodo == venta.getMetodoPago() ? venta.getTotal() : BigDecimal.ZERO;
        }
        return cierres.buscar(caja.getIdCaja())
                .map(c -> metodo == MetodoPago.EFECTIVO ? c.efectivoEsperado() : c.transferenciaEsperada())
                .orElse(metodo == MetodoPago.EFECTIVO ? caja.getTotalEfectivo() : caja.getTotalTransferencia());
    }

    private static void exigirCerrada(Caja caja) {
        if (caja.getEstadoCaja() != EstadoCaja.CERRADA) {
            throw new ErrorDeNegocio(HttpStatus.CONFLICT, "CAJA_ABIERTA", "La caja debe estar cerrada");
        }
    }
}
