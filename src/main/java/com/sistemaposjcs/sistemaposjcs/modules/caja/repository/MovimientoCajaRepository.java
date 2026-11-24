package com.sistemaposjcs.sistemaposjcs.modules.caja.repository;

import com.sistemaposjcs.sistemaposjcs.modules.caja.model.MovimientoCaja;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovimientoCajaRepository extends JpaRepository<MovimientoCaja, Long> {

    List<MovimientoCaja> findByCaja_IdCajaOrderByFechaDesc(Long idCaja);

}