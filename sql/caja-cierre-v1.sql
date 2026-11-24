-- Ejecutar con psql -X -v ON_ERROR_STOP=1 -f y PGCLIENTENCODING=UTF8.
-- Seleccionar public en la instalación. Las pruebas usan un PostgreSQL separado.
BEGIN;
SET LOCAL lock_timeout = '5s';
LOCK TABLE cajas, modulos, acciones_modulo IN SHARE ROW EXCLUSIVE MODE;

DO $$
BEGIN
    IF (SELECT count(*) FROM modulos WHERE codigo_modulo = 'CAJAS') <> 1
       OR (SELECT count(*) FROM modulos WHERE codigo_modulo = 'VENTAS') <> 1 THEN
        RAISE EXCEPTION 'Se necesita exactamente un módulo CAJAS y uno VENTAS';
    END IF;
    IF EXISTS (SELECT 1 FROM cajas WHERE estado_caja = 'ABIERTA' GROUP BY id_cajero HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Hay usuarios con varias cajas abiertas';
    END IF;
END $$;

CREATE UNIQUE INDEX ux_cajas_abierta_por_cajero ON cajas (id_cajero) WHERE estado_caja = 'ABIERTA';
CREATE INDEX ix_ventas_caja_activas ON ventas (id_caja) WHERE estado = true;
CREATE INDEX ix_movimientos_caja_caja ON movimientos_caja (id_caja);
ALTER TABLE ventas ADD CONSTRAINT uk_ventas_id_y_caja UNIQUE (id_venta, id_caja);

CREATE TABLE cierres_caja (
    id_caja bigint PRIMARY KEY REFERENCES cajas(id_caja),
    id_usuario_cierre bigint NOT NULL REFERENCES usuarios(id_usuario),
    fecha_cierre timestamp without time zone NOT NULL,
    observacion_cierre varchar(500),
    resultado_cierre varchar(30) NOT NULL,
    efectivo_esperado numeric(38,2) NOT NULL,
    transferencia_esperada numeric(38,2) NOT NULL,
    efectivo_real numeric(38,2),
    transferencia_real numeric(38,2),
    diferencia_efectivo numeric(38,2),
    diferencia_transferencia numeric(38,2),
    monto_final numeric(38,2),
    CONSTRAINT ck_cierre_coherente CHECK (
        (resultado_cierre = 'CIERRE_SIN_CONTEO' AND efectivo_real IS NULL AND transferencia_real IS NULL
            AND diferencia_efectivo IS NULL AND diferencia_transferencia IS NULL AND monto_final IS NULL)
        OR
        (resultado_cierre IN ('CIERRE_OK', 'CIERRE_CON_DIFERENCIA')
            AND efectivo_real IS NOT NULL AND transferencia_real IS NOT NULL
            AND diferencia_efectivo IS NOT NULL AND diferencia_transferencia IS NOT NULL AND monto_final IS NOT NULL
            AND efectivo_real >= 0 AND transferencia_real >= 0
            AND diferencia_efectivo = efectivo_real - efectivo_esperado
            AND diferencia_transferencia = transferencia_real - transferencia_esperada
            AND monto_final = efectivo_real + transferencia_real
            AND ((resultado_cierre = 'CIERRE_OK') = (diferencia_efectivo = 0 AND diferencia_transferencia = 0))
            AND (resultado_cierre = 'CIERRE_OK' OR COALESCE(length(btrim(observacion_cierre)), 0) > 0))
    )
);

CREATE TABLE ajustes_caja (
    id_ajuste bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_caja bigint NOT NULL REFERENCES cajas(id_caja),
    id_venta bigint,
    id_usuario bigint NOT NULL REFERENCES usuarios(id_usuario),
    fecha timestamp without time zone NOT NULL,
    motivo varchar(500) NOT NULL CHECK (length(btrim(motivo)) > 0),
    importe_anterior numeric(38,2) NOT NULL,
    importe_ajustado numeric(38,2) NOT NULL CHECK (importe_ajustado >= 0 AND importe_ajustado <> importe_anterior),
    metodo_pago varchar(20) NOT NULL CHECK (metodo_pago IN ('EFECTIVO','TRANSFERENCIA')),
    impacto_efectivo_fisico boolean NOT NULL CHECK (NOT impacto_efectivo_fisico OR metodo_pago = 'EFECTIVO'),
    CONSTRAINT fk_ajuste_venta_caja FOREIGN KEY (id_venta, id_caja) REFERENCES ventas(id_venta, id_caja)
);
CREATE INDEX ix_ajustes_caja_historial ON ajustes_caja (id_caja, id_ajuste DESC);

CREATE FUNCTION impedir_reescritura_cuadre() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'El registro contable es inmutable' USING ERRCODE = '23514';
END;
$$;
CREATE TRIGGER trg_cierres_caja_inmutables BEFORE UPDATE OR DELETE ON cierres_caja
    FOR EACH ROW EXECUTE FUNCTION impedir_reescritura_cuadre();
CREATE TRIGGER trg_ajustes_caja_inmutables BEFORE UPDATE OR DELETE ON ajustes_caja
    FOR EACH ROW EXECUTE FUNCTION impedir_reescritura_cuadre();

INSERT INTO acciones_modulo (modulo_id, codigo, nombre, descripcion)
SELECT m.id_modulo, a.codigo, a.nombre, a.descripcion
FROM modulos m JOIN (VALUES
    ('VENTAS', 'AJUSTAR_CERRADA', 'Ajustar caja cerrada', 'Registrar una corrección separada después del cierre.'),
    ('CAJAS', 'CONSULTA_CIERRE', 'Consultar cierre', 'Consultar la fotografía de un cierre de caja.'),
    ('CAJAS', 'REPORTE_CIERRE', 'Reportar cierre', 'Consultar el reporte histórico y los ajustes posteriores.')
) AS a(modulo,codigo,nombre,descripcion) ON a.modulo = m.codigo_modulo
ON CONFLICT (modulo_id, codigo) DO NOTHING;
COMMIT;
