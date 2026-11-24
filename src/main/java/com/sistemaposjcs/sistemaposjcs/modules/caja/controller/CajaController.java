package com.sistemaposjcs.sistemaposjcs.modules.caja.controller;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.*;

import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.AbrirCajaRequest;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.CajaDTO;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.CerrarCajaDTO;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.Caja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.service.CajaService;
import com.sistemaposjcs.sistemaposjcs.modules.caja.service.CajaService.ImportesEsperados;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.EstadoCaja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.CierreCajaResponse;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;


@RestController
@RequestMapping("/api/cajas")
public class CajaController {

    private final CajaService cajaService;

    public CajaController(CajaService cajaService) {
        this.cajaService = cajaService;
    }

    // 🔹 Convertir Caja a DTO
    private CajaDTO convertirCaja(Caja c) {
        return convertirCaja(c, false);
    }

    private CajaDTO convertirCaja(Caja c, boolean incluirDatosDelCierre) {
        return convertirCaja(c, cajaService.importesEsperados(List.of(c)).get(c.getIdCaja()),
                cajaService.fotografias(List.of(c)).get(c.getIdCaja()), incluirDatosDelCierre);
    }

    private Page<CajaDTO> convertirCajas(Page<Caja> cajas) {
        var esperados = cajaService.importesEsperados(cajas.getContent());
        var fotos = cajaService.fotografias(cajas.getContent());
        return cajas.map(caja -> convertirCaja(caja, esperados.get(caja.getIdCaja()), fotos.get(caja.getIdCaja()), false));
    }

    private CajaDTO convertirCaja(Caja c, ImportesEsperados esperados, CierreCajaResponse foto, boolean incluirDatosDelCierre) {
        boolean sinConteo = c.getEstadoCaja() == EstadoCaja.CERRADA && !c.tieneConteoReal();
        return new CajaDTO(
                c.getIdCaja(),
                c.getUsuario().getIdUsuario(),
                c.getUsuario().getNombreCompleto(),
                c.getFechaApertura(),
                c.getFechaCierre(),
                c.getMontoInicial(),
                c.getTotalVentas(),
                c.getTotalEfectivo(),
                c.getTotalTransferencia(),
                sinConteo ? null : c.getMontoFinal(),
                c.getEfectivoReal(),
                c.getTransferenciaReal(),
                c.getDiferenciaEfectivo(),
                c.getDiferenciaTransferencia(),
                c.getEstadoCaja(),
                foto != null ? foto.efectivoEsperado() : esperados.efectivo(),
                foto != null ? foto.transferenciaEsperada() : esperados.transferencia(),
                c.tieneConteoReal(),
                foto != null && incluirDatosDelCierre ? foto.idUsuarioCierre() : null,
                foto != null && incluirDatosDelCierre ? foto.observacionCierre() : null,
                foto != null ? foto.resultadoCierre() : null
        );
    }

    // ✅ 1. Obtener caja por ID
    @GetMapping("/{id}")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CONSULTA_ADMINISTRATIVA")
    public ResponseEntity<CajaDTO> getCajaById(@PathVariable Long id) {
        Caja caja = cajaService.getCajaById(id);
        return ResponseEntity.ok(convertirCaja(caja));
    }

    // ✅ 2. Listar cajas abiertas
    @GetMapping("/abiertas")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CONSULTA_ADMINISTRATIVA")
    public Page<CajaDTO> getCajasAbiertas(Pageable pageable) {
        return convertirCajas(cajaService.getCajasAbiertas(pageable));
    }

    // ✅ 3. Abrir caja
    @PostMapping("/abrir")
    public ResponseEntity<CajaDTO> abrirCaja(@RequestBody AbrirCajaRequest dto) {

        Caja caja = cajaService.abrirCaja(
                dto.idUsuario(),
                dto.montoInicial()
        );

        return ResponseEntity.ok(convertirCaja(caja));
    }

    // ✅ 4. Cerrar caja
    @PostMapping("/cerrar")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CERRAR_PROPIA")
    public ResponseEntity<CajaDTO> cerrarCaja(@RequestBody CerrarCajaDTO dto) {

        Caja caja = cajaService.cerrarCaja(
            dto.getIdUsuario(),
            dto.getCajaActivaId(),
            dto.getEfectivoReal(),
            dto.getTransferenciaReal(),
            dto.getObservacion()
        );

        return ResponseEntity.ok(convertirCaja(caja, true));
    }

    // ✅ 5. Listar cajas cerradas
    @GetMapping("/cerradas")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CONSULTA_ADMINISTRATIVA")
    public Page<CajaDTO> getCajasCerradas(Pageable pageable) {
        return convertirCajas(cajaService.getCajasCerradas(pageable));
    }

    @GetMapping("/activa")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CONSULTA_PROPIA")
    public CajaDTO cajaPropia() {
        return convertirCaja(cajaService.obtenerCajaActivaPorUsuario(null));
    }

    // ✅ 6. Obtener caja por IDUsuario
    @GetMapping("/{idUsuario}/activa")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CONSULTA_PROPIA")
    public ResponseEntity<CajaDTO> getCajaByIdUsuario(@PathVariable Long idUsuario) {
        Caja caja = cajaService.obtenerCajaActivaPorUsuario(idUsuario);
        return ResponseEntity.ok(convertirCaja(caja));
    }

        @GetMapping("/search")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CONSULTA_ADMINISTRATIVA")
    public Page<CajaDTO> searchCajas(
        Pageable pageable,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) Long idCaja,
        @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate fechaApertura,
        @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate fechaCierre,
        @RequestParam(required = false) EstadoCaja estado
    ) {
        return convertirCajas(cajaService.searchCajas(
            pageable, search, idCaja, fechaApertura, fechaCierre, estado
        ));
    }

    @PostMapping("/cerrar/admin/{idCaja}")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CIERRE_FORZADO")
    public ResponseEntity<?> cerrarCajaAdmin(@PathVariable Long idCaja,
            @RequestBody(required = false) CierreForzadoRequest solicitud) {
        cajaService.cerrarCajaForzadoAdmin(idCaja, solicitud == null ? null : solicitud.observacion());
        return ResponseEntity.ok("Caja cerrada por administrador");
    }

    public record CierreForzadoRequest(String observacion) {}
}
