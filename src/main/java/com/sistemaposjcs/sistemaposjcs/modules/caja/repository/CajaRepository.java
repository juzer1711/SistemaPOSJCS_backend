package com.sistemaposjcs.sistemaposjcs.modules.caja.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.sistemaposjcs.sistemaposjcs.modules.caja.model.Caja;
import com.sistemaposjcs.sistemaposjcs.modules.caja.model.EstadoCaja;

public interface CajaRepository extends JpaRepository<Caja, Long>, JpaSpecificationExecutor<Caja> {

    interface ImportesCaja {
        Long getIdCaja();
        BigDecimal getVentasEfectivo();
        BigDecimal getVentasTransferencia();
        BigDecimal getSaldoMovimientos();
    }

    @Query(value = """
            SELECT c.id_caja AS "idCaja",
                   COALESCE(v.efectivo, 0) AS "ventasEfectivo",
                   COALESCE(v.transferencia, 0) AS "ventasTransferencia",
                   COALESCE(m.saldo, 0) AS "saldoMovimientos"
            FROM cajas c
            LEFT JOIN (
                SELECT id_caja,
                       SUM(total) FILTER (WHERE metodo_pago = 'EFECTIVO') AS efectivo,
                       SUM(total) FILTER (WHERE metodo_pago = 'TRANSFERENCIA') AS transferencia
                FROM ventas
                WHERE estado = true AND id_caja IN (:ids)
                GROUP BY id_caja
            ) v ON v.id_caja = c.id_caja
            LEFT JOIN (
                SELECT id_caja, SUM(CASE tipo WHEN 'ENTRADA' THEN monto WHEN 'SALIDA' THEN -monto END) AS saldo
                FROM movimientos_caja
                WHERE id_caja IN (:ids)
                GROUP BY id_caja
            ) m ON m.id_caja = c.id_caja
            WHERE c.id_caja IN (:ids)
            """, nativeQuery = true)
    List<ImportesCaja> importesPorCaja(Collection<Long> ids);

    Page<Caja> findByEstadoCaja(Pageable Pageable, EstadoCaja estadoCaja);

    List<Caja> findByEstadoCaja(EstadoCaja estadoCaja);

    List<Caja> findByUsuarioIdUsuario(Long idUsuario);

    Optional<Caja> findByEstadoCajaAndUsuarioIdUsuario(EstadoCaja estadoCaja, Long idUsuario);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select c from Caja c where c.usuario.idUsuario = :usuarioId and c.estadoCaja = :estado")
    Optional<Caja> cajaPorUsuarioParaActualizar(Long usuarioId, EstadoCaja estado);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Caja c where c.idCaja = :idCaja and c.usuario.idUsuario = :usuarioId")
    Optional<Caja> cajaPropiaParaActualizar(Long idCaja, Long usuarioId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select c from Caja c where c.idCaja = :idCaja")
    Optional<Caja> cajaParaActualizar(Long idCaja);

    boolean existsByUsuarioIdUsuarioAndEstadoCaja(Long idUsuario, EstadoCaja estadoCaja);

    long countByEstadoCaja(EstadoCaja estadoCaja);

    List<Caja> findTop5ByEstadoCajaOrderByFechaAperturaDesc(EstadoCaja estadoCaja);

    Optional<Caja> findTopByEstadoCajaOrderByFechaCierreDesc(EstadoCaja estadoCaja);

}
