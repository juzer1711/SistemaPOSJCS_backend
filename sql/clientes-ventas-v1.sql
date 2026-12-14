-- Clientes y consumidor final. Ejecutar con psql -X -v ON_ERROR_STOP=1.
-- No elimina clientes ni ventas existentes y no concede permisos nuevos.
BEGIN;
SET LOCAL lock_timeout = '5s';
LOCK TABLE clientes, ventas, modulos, acciones_modulo IN SHARE ROW EXCLUSIVE MODE;

ALTER TABLE ventas ADD COLUMN IF NOT EXISTS tipo_comprador varchar(24);
UPDATE ventas SET tipo_comprador = 'CLIENTE_REGISTRADO' WHERE tipo_comprador IS NULL;
ALTER TABLE ventas ALTER COLUMN tipo_comprador SET DEFAULT 'CLIENTE_REGISTRADO';
ALTER TABLE ventas ALTER COLUMN tipo_comprador SET NOT NULL;
ALTER TABLE ventas DROP CONSTRAINT IF EXISTS ck_ventas_tipo_comprador;
ALTER TABLE ventas ADD CONSTRAINT ck_ventas_tipo_comprador CHECK (
    (tipo_comprador = 'CONSUMIDOR_FINAL' AND id_cliente IS NULL)
    OR (tipo_comprador = 'CLIENTE_REGISTRADO' AND id_cliente IS NOT NULL)
);
ALTER TABLE ventas ALTER COLUMN id_cliente DROP NOT NULL;

DO $$
DECLARE c record;
BEGIN
    FOR c IN
        SELECT conname FROM pg_constraint
        WHERE conrelid = 'clientes'::regclass
          AND contype = 'u'
          AND pg_get_constraintdef(oid) IN ('UNIQUE (documento)', 'UNIQUE (identificador_nit)')
    LOOP
        EXECUTE format('ALTER TABLE clientes DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS ux_clientes_tipo_documento_numero
    ON clientes (tipo_documento, documento);
CREATE INDEX IF NOT EXISTS ix_clientes_activos_selector
    ON clientes (id_cliente) WHERE estado = true;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'clientes'::regclass
          AND conname = 'ck_clientes_estado_no_nulo'
    ) THEN
        ALTER TABLE clientes ADD CONSTRAINT ck_clientes_estado_no_nulo CHECK (estado IS NOT NULL) NOT VALID;
    END IF;
END $$;
UPDATE clientes SET estado = true WHERE estado IS NULL;
ALTER TABLE clientes VALIDATE CONSTRAINT ck_clientes_estado_no_nulo;
ALTER TABLE clientes ALTER COLUMN estado SET NOT NULL;

INSERT INTO acciones_modulo (modulo_id, codigo, nombre, descripcion)
SELECT m.id_modulo, a.codigo, a.nombre, a.descripcion
FROM modulos m
JOIN (VALUES
    ('CONSULTA_SELECTOR', 'Consultar selector', 'Buscar clientes activos desde una venta.'),
    ('INSERCION_POS', 'Crear desde POS', 'Crear un cliente mínimo durante una venta.')
) AS a(codigo, nombre, descripcion) ON m.codigo_modulo = 'CLIENTES'
ON CONFLICT (modulo_id, codigo) DO NOTHING;

COMMIT;
