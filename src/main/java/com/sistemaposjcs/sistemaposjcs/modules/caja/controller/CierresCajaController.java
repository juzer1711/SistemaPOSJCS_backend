package com.sistemaposjcs.sistemaposjcs.modules.caja.controller;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.AccionRequerida;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.ModuloProtegido;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.AjusteCajaRequest;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.AjusteCajaResponse;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.CierreCajaResponse;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.ReporteCierreResponse;
import com.sistemaposjcs.sistemaposjcs.modules.caja.service.CierresCajaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cajas/{idCaja}")
public class CierresCajaController {
    private final CierresCajaService cierres;

    public CierresCajaController(CierresCajaService cierres) {
        this.cierres = cierres;
    }

    @GetMapping("/cierre")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("CONSULTA_CIERRE")
    public CierreCajaResponse consultar(@PathVariable Long idCaja) {
        return cierres.consultar(idCaja);
    }

    @GetMapping("/reporte-cierre")
    @ModuloProtegido("CAJAS")
    @AccionRequerida("REPORTE_CIERRE")
    public ReporteCierreResponse reportar(@PathVariable Long idCaja,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return cierres.reportar(idCaja, page, size);
    }

    @PostMapping("/ajustes")
    @ResponseStatus(HttpStatus.CREATED)
    @ModuloProtegido("VENTAS")
    @AccionRequerida("AJUSTAR_CERRADA")
    public AjusteCajaResponse ajustar(@PathVariable Long idCaja, @Valid @RequestBody AjusteCajaRequest solicitud) {
        return cierres.registrarAjuste(idCaja, solicitud);
    }
}
