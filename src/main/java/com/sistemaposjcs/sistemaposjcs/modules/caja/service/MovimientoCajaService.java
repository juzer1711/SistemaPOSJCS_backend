package com.sistemaposjcs.sistemaposjcs.modules.caja.service;

import com.sistemaposjcs.sistemaposjcs.modules.caja.model.Caja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.MovimientoCaja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.repository.CajaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.caja.repository.MovimientoCajaRepository;
import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;

import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.MovimientoCajaDTO;
import com.sistemaposjcs.sistemaposjcs.modules.usuarios.model.Usuario;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MovimientoCajaService {

    private final MovimientoCajaRepository movimientoRepo;
    private final CajaRepository cajaRepo;
    private final UsuarioAuthService identidad;
    private final AuditoriaService auditoriaService;

    @Transactional
    public MovimientoCajaDTO registrarMovimiento(MovimientoCajaDTO dto) {

        Usuario usuario = identidad.getUsuarioLogueado();
        if (dto.getIdUsuario() != null && !usuario.getIdUsuario().equals(dto.getIdUsuario())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes operar con otra identidad");
        }
        if (dto.getIdCaja() == null || dto.getTipo() == null || dto.getMonto() == null
                || dto.getMonto().signum() <= 0 || dto.getMonto().scale() > 2
                || dto.getMonto().precision() - dto.getMonto().scale() > 36
                || dto.getMotivo() == null || dto.getMotivo().isBlank() || dto.getMotivo().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Movimiento inválido");
        }
        Caja caja = cajaRepo.cajaParaActualizar(dto.getIdCaja())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Caja no encontrada"));
        if (!usuario.getIdUsuario().equals(caja.getUsuario().getIdUsuario())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes operar tu caja");
        }
        CajaService.exigirAbierta(caja);

        MovimientoCaja mov = new MovimientoCaja();
        mov.setCaja(caja);
        mov.setUsuario(usuario);
        mov.setTipo(dto.getTipo());
        mov.setMonto(dto.getMonto());
        mov.setMotivo(dto.getMotivo());

        // Saldo antes del movimiento
        BigDecimal saldoAnterior = caja.getMontoFinal();

        String accion;
        String descripcion;

        if (dto.getTipo().name().equals("ENTRADA")) {
            caja.setMontoFinal(saldoAnterior.add(dto.getMonto()));
            accion = "ENTRADA";
            descripcion = "Entrada de caja registrada.";
        } else {
            caja.setMontoFinal(saldoAnterior.subtract(dto.getMonto()));
            accion = "SALIDA";
            descripcion = "Salida de caja registrada.";
        }

        movimientoRepo.save(mov);
        cajaRepo.save(caja);

        auditoriaService.registrar(
            usuario,
            "MOVIMIENTO CAJA",
            accion,
            String.format(
                "%s\nMonto: %s\nSaldo: %s → %s\nMotivo: %s",
                descripcion,
                dto.getMonto(),
                saldoAnterior,
                caja.getMontoFinal(),
                dto.getMotivo()
            )
        );

        return toDTO(mov);
    }

    public List<MovimientoCajaDTO> listarPorCaja(Long idCaja){
        return movimientoRepo.findByCaja_IdCajaOrderByFechaDesc(idCaja)
                .stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    private MovimientoCajaDTO toDTO(MovimientoCaja m){
        return MovimientoCajaDTO.builder()
                .idMovimiento(m.getIdMovimiento())
                .idCaja(m.getCaja().getIdCaja())
                .idUsuario(m.getUsuario().getIdUsuario())
                .tipo(m.getTipo())
                .monto(m.getMonto())
                .motivo(m.getMotivo())
                .fecha(m.getFecha())
                .build();
    }
}
