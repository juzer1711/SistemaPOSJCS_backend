package com.sistemaposjcs.sistemaposjcs.modules.autorizacion.repository;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.AccionModulo;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AccionModuloRepository {
    private final JdbcClient jdbc;

    public AccionModuloRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    // El catálogo lo administra la migración, no ddl-auto de Hibernate.
    public boolean disponible() {
        return jdbc.sql("select to_regclass('acciones_modulo') is not null and to_regclass('permisos_usuario_accion') is not null")
                .query(Boolean.class).single();
    }

    public List<AccionModulo> activas(long moduloId) {
        return jdbc.sql("""
                select id_accion, modulo_id, codigo, nombre, descripcion, activa
                from acciones_modulo where modulo_id=:moduloId and activa order by id_accion
                """).param("moduloId", moduloId).query(AccionModulo.class).list();
    }

    public Optional<Long> idActivo(long moduloId, String codigo) {
        return jdbc.sql("select id_accion from acciones_modulo where modulo_id=:moduloId and codigo=:codigo and activa")
                .param("moduloId", moduloId).param("codigo", codigo).query(Long.class).optional();
    }

    public void crearGenerales(long moduloId) {
        jdbc.sql("""
                insert into acciones_modulo (modulo_id,codigo,nombre,descripcion)
                select :moduloId,codigo,nombre,descripcion from (values
                    ('CONSULTA','Consultar','Leer los datos del módulo.'),
                    ('INSERCION','Crear','Registrar datos en el módulo.'),
                    ('ACTUALIZACION','Actualizar','Modificar datos del módulo.'),
                    ('REPORTE','Reportar','Consultar informes o exportar datos.'),
                    ('DELETE','Eliminar','Ejecutar operaciones que exijan eliminación.')
                ) v(codigo,nombre,descripcion)
                on conflict (modulo_id,codigo) do nothing
                """).param("moduloId", moduloId).update();
    }
}
