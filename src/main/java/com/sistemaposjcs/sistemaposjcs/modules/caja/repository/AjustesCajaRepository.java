package com.sistemaposjcs.sistemaposjcs.modules.caja.repository;

import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.MetodoPago;
import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.AjusteCajaResponse;
import java.math.BigDecimal;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AjustesCajaRepository {
    private final JdbcClient jdbc;

    public AjustesCajaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<BigDecimal> ultimoImporte(Long caja, Long venta, MetodoPago metodo) {
        return jdbc.sql("""
                SELECT importe_ajustado FROM ajustes_caja WHERE id_caja = :caja
                    AND id_venta IS NOT DISTINCT FROM :venta AND metodo_pago = :metodo
                ORDER BY id_ajuste DESC LIMIT 1
                """).param("caja", caja).param("venta", venta, Types.BIGINT).param("metodo", metodo.name())
                .query(BigDecimal.class).optional();
    }

    public AjusteCajaResponse insertar(AjusteCajaResponse a) {
        return jdbc.sql("""
                INSERT INTO ajustes_caja (id_caja, id_venta, id_usuario, fecha, motivo,
                    importe_anterior, importe_ajustado, metodo_pago, impacto_efectivo_fisico)
                VALUES (:caja, :venta, :usuario, :fecha, :motivo, :anterior, :ajustado, :metodo, :fisico)
                RETURNING *
                """).param("caja", a.idCaja()).param("venta", a.idVenta(), Types.BIGINT)
                .param("usuario", a.idUsuario()).param("fecha", a.fecha()).param("motivo", a.motivo())
                .param("anterior", a.importeAnterior()).param("ajustado", a.importeAjustado())
                .param("metodo", a.metodoPago().name()).param("fisico", a.impactoEfectivoFisico())
                .query(AjusteCajaResponse.class).single();
    }

    public List<AjusteCajaResponse> listar(Long idCaja, long offset, int size) {
        return jdbc.sql("""
                SELECT * FROM ajustes_caja WHERE id_caja = :caja ORDER BY id_ajuste DESC LIMIT :size OFFSET :offset
                """).param("caja", idCaja).param("size", size).param("offset", offset)
                .query(AjusteCajaResponse.class).list();
    }

    public long contar(Long idCaja) {
        return jdbc.sql("SELECT count(*) FROM ajustes_caja WHERE id_caja = :caja")
                .param("caja", idCaja).query(Long.class).single();
    }
}
