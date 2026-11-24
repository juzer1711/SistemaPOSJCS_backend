package com.sistemaposjcs.sistemaposjcs.modules.caja.repository;

import com.sistemaposjcs.sistemaposjcs.modules.caja.dto.CierreCajaResponse;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class CierresCajaRepository {
    private final JdbcClient jdbc;

    public CierresCajaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CierreCajaResponse> buscar(Long idCaja) {
        return jdbc.sql("SELECT * FROM cierres_caja WHERE id_caja = :id")
                .param("id", idCaja).query(CierreCajaResponse.class).optional();
    }

    public List<CierreCajaResponse> buscarTodos(Collection<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return jdbc.sql("SELECT * FROM cierres_caja WHERE id_caja IN (:ids)")
                .param("ids", ids).query(CierreCajaResponse.class).list();
    }

    public void insertar(CierreCajaResponse c) {
        jdbc.sql("""
                INSERT INTO cierres_caja (id_caja, id_usuario_cierre, fecha_cierre, observacion_cierre, resultado_cierre,
                    efectivo_esperado, transferencia_esperada, efectivo_real, transferencia_real,
                    diferencia_efectivo, diferencia_transferencia, monto_final)
                VALUES (:id, :usuario, :fecha, :observacion, :resultado, :esperado, :transferenciaEsperada,
                    :real, :transferenciaReal, :difEfectivo, :difTransferencia, :finalReal)
                """).param("id", c.idCaja()).param("usuario", c.idUsuarioCierre()).param("fecha", c.fechaCierre())
                .param("observacion", c.observacionCierre()).param("resultado", c.resultadoCierre().name())
                .param("esperado", c.efectivoEsperado()).param("transferenciaEsperada", c.transferenciaEsperada())
                .param("real", c.efectivoReal()).param("transferenciaReal", c.transferenciaReal())
                .param("difEfectivo", c.diferenciaEfectivo()).param("difTransferencia", c.diferenciaTransferencia())
                .param("finalReal", c.montoFinal()).update();
    }
}
