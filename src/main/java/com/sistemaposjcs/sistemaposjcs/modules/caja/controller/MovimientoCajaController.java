package com.sistemaposjcs.sistemaposjcs.modules.caja.controller;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.*;

import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.MovimientoCajaDTO;
import com.sistemaposjcs.sistemaposjcs.modules.caja.service.MovimientoCajaService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@ModuloProtegido("CAJAS")
@RequestMapping("/api/movimientos-caja")
@RequiredArgsConstructor
public class MovimientoCajaController {

    private final MovimientoCajaService service;

    @PostMapping
    @AccionRequerida("REGISTRAR_MOVIMIENTO")
    public MovimientoCajaDTO registrar(@RequestBody MovimientoCajaDTO dto){
        return service.registrarMovimiento(dto);
    }

    @GetMapping("/caja/{idCaja}")
    @AccionRequerida("CONSULTA_ADMINISTRATIVA")
    public List<MovimientoCajaDTO> listarPorCaja(@PathVariable Long idCaja){
        return service.listarPorCaja(idCaja);
    }
}
