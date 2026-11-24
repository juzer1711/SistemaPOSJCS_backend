package com.sistemaposjcs.sistemaposjcs.modules.autorizacion.repository;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.dto.AccionPermisoResponse;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoUsuarioAccion;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PermisoUsuarioAccionRepository {
    private final JdbcClient jdbc;

    public PermisoUsuarioAccionRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public record Celda(Long moduloId, String codigoModulo, AccionPermisoResponse accion) {}

    public List<Celda> matriz(long usuarioId, List<Long> modulos) {
        if (modulos.isEmpty()) return List.of();
        return jdbc.sql("""
                select a.modulo_id, m.codigo_modulo, a.codigo, a.nombre, a.descripcion, coalesce(p.concedida,false) concedida
                from acciones_modulo a join modulos m on m.id_modulo=a.modulo_id
                left join permisos_usuario_accion p on p.accion_id=a.id_accion and p.usuario_id=:usuarioId
                where a.activa and a.modulo_id in (:modulos)
                order by a.modulo_id,a.id_accion
                """).param("usuarioId", usuarioId).param("modulos", modulos).query(this::celda).list();
    }

    public List<Celda> concedidas(String username) {
        return jdbc.sql("""
                select a.modulo_id,m.codigo_modulo,a.codigo,a.nombre,a.descripcion,p.concedida
                from permisos_usuario_accion p join usuarios u on u.id_usuario=p.usuario_id
                join acciones_modulo a on a.id_accion=p.accion_id join modulos m on m.id_modulo=a.modulo_id
                where u.username=:username and u.estado=true and a.activa and p.concedida
                order by m.codigo_modulo,a.id_accion
                """).param("username", username).query(this::celda).list();
    }

    public boolean concedida(String username, String modulo, String accion) {
        return jdbc.sql("""
                select exists(select 1 from permisos_usuario_accion p
                join usuarios u on u.id_usuario=p.usuario_id
                join acciones_modulo a on a.id_accion=p.accion_id join modulos m on m.id_modulo=a.modulo_id
                where u.username=:username and u.estado=true and a.activa and p.concedida
                  and m.codigo_modulo=:modulo and a.codigo=:accion)
                """).param("username",username).param("modulo",modulo).param("accion",accion).query(Boolean.class).single();
    }

    public Optional<PermisoUsuarioAccion> obtener(long usuarioId, long accionId) {
        return jdbc.sql("select * from permisos_usuario_accion where usuario_id=:usuarioId and accion_id=:accionId")
                .param("usuarioId", usuarioId).param("accionId", accionId).query(PermisoUsuarioAccion.class).optional();
    }

    public void guardar(long usuarioId,long accionId,boolean valor) {
        jdbc.sql("""
                insert into permisos_usuario_accion (usuario_id,accion_id,concedida)
                values (:usuarioId,:accionId,:valor)
                on conflict (usuario_id,accion_id) do update
                set concedida=excluded.concedida, fecha_actualizacion=current_timestamp
                """).param("usuarioId",usuarioId).param("accionId",accionId).param("valor",valor).update();
    }

    private Celda celda(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Celda(rs.getLong("modulo_id"), rs.getString("codigo_modulo"),
                new AccionPermisoResponse(rs.getString("codigo"),rs.getString("nombre"),rs.getString("descripcion"),
                        rs.getBoolean("concedida")));
    }
}
