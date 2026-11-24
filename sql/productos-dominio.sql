-- Revisar en una copia aislada antes de arrancar Hibernate con ddl-auto=update.
-- No se ejecuta automaticamente. No asigna EXENTO/EXCLUIDO a los IVA_0 antiguos.
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM productos WHERE length(nombre) > 100 OR length(descripcion) > 500
        OR length(codigo_barras) > 20 OR costo IS NULL OR costo <= 0
        OR precioventa IS NULL OR precioventa <= 0 OR costo <> round(costo, 2)
        OR precioventa <> round(precioventa, 2) OR abs(costo) >= 100000000000000000
        OR abs(precioventa) >= 100000000000000000 OR stock_actual < 0 OR stock_minimo < 0) THEN
        RAISE EXCEPTION 'Productos incompatibles: revisar longitudes, importes y existencias antes de migrar';
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS tratamientos_iva (
    codigo varchar(30) PRIMARY KEY,
    descripcion varchar(100) NOT NULL,
    naturaleza varchar(15) NOT NULL,
    porcentaje numeric(5,2),
    activo boolean NOT NULL
);

-- Hibernate puede haber creado previamente la tabla sin esta restriccion.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_tratamiento_iva'
            AND conrelid = 'tratamientos_iva'::regclass) THEN
        ALTER TABLE tratamientos_iva ADD CONSTRAINT ck_tratamiento_iva CHECK (
            (naturaleza = 'GRAVADO' AND porcentaje IS NOT NULL AND porcentaje > 0 AND porcentaje <= 100)
            OR (naturaleza = 'EXENTO' AND porcentaje IS NOT NULL AND porcentaje = 0)
            OR (naturaleza = 'EXCLUIDO' AND porcentaje IS NULL)
        );
    END IF;
END $$;

INSERT INTO tratamientos_iva (codigo, descripcion, naturaleza, porcentaje, activo) VALUES
    ('GRAVADO_19', 'Gravado al 19 %', 'GRAVADO', 19, true),
    ('GRAVADO_5', 'Gravado al 5 %', 'GRAVADO', 5, true),
    ('EXENTO_0', 'Exento de IVA', 'EXENTO', 0, true),
    ('EXCLUIDO', 'Excluido de IVA', 'EXCLUIDO', NULL, true)
ON CONFLICT (codigo) DO NOTHING;

ALTER TABLE productos ADD COLUMN IF NOT EXISTS codigo_interno varchar(50);
ALTER TABLE productos ADD COLUMN IF NOT EXISTS unidad_medida varchar(10);
ALTER TABLE productos ADD COLUMN IF NOT EXISTS tratamiento_iva_codigo varchar(30);
ALTER TABLE productos ALTER COLUMN codigo_barras DROP NOT NULL;
ALTER TABLE productos ALTER COLUMN codigo_barras TYPE varchar(20);
ALTER TABLE productos ALTER COLUMN nombre TYPE varchar(100);
ALTER TABLE productos ALTER COLUMN descripcion TYPE varchar(500);
ALTER TABLE productos ALTER COLUMN costo TYPE numeric(19,2);
ALTER TABLE productos ALTER COLUMN precioventa TYPE numeric(19,2);
ALTER TABLE productos ALTER COLUMN precio_sin_iva TYPE numeric(19,2);

-- Solo se manejaban cantidades enteras; UNIDAD no introduce venta fraccionada.
UPDATE productos SET unidad_medida = 'UNIDAD' WHERE unidad_medida IS NULL;
ALTER TABLE productos ALTER COLUMN unidad_medida SET NOT NULL;

UPDATE productos SET tratamiento_iva_codigo = 'GRAVADO_19'
    WHERE tratamiento_iva_codigo IS NULL AND iva = 'IVA_19';
UPDATE productos SET tratamiento_iva_codigo = 'GRAVADO_5'
    WHERE tratamiento_iva_codigo IS NULL AND iva = 'IVA_5';

CREATE UNIQUE INDEX IF NOT EXISTS uk_producto_codigo_interno ON productos(codigo_interno);
-- No duplicar el indice si el esquema legacy ya garantiza la unicidad del codigo de barras.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_index i JOIN pg_attribute a
            ON a.attrelid = i.indrelid AND a.attnum = i.indkey[0]
        WHERE i.indrelid = 'productos'::regclass AND i.indisunique
            AND i.indnkeyatts = 1 AND i.indpred IS NULL AND a.attname = 'codigo_barras'
    ) THEN
        CREATE UNIQUE INDEX uk_codigo_barras ON productos(codigo_barras);
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint c
        JOIN pg_attribute origen ON origen.attrelid = c.conrelid AND c.conkey = ARRAY[origen.attnum]
        JOIN pg_attribute destino ON destino.attrelid = c.confrelid AND c.confkey = ARRAY[destino.attnum]
        WHERE c.contype = 'f' AND c.convalidated AND c.conrelid = 'productos'::regclass
            AND c.confrelid = 'tratamientos_iva'::regclass
            AND origen.attname = 'tratamiento_iva_codigo' AND destino.attname = 'codigo'
    ) THEN
        ALTER TABLE productos ADD CONSTRAINT fk_producto_tratamiento_iva
            FOREIGN KEY (tratamiento_iva_codigo) REFERENCES tratamientos_iva(codigo);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_producto_identificacion'
            AND conrelid = 'productos'::regclass) THEN
        ALTER TABLE productos ADD CONSTRAINT ck_producto_identificacion CHECK (
            nullif(btrim(codigo_interno), '') IS NOT NULL OR nullif(btrim(codigo_barras), '') IS NOT NULL);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_producto_stock'
            AND conrelid = 'productos'::regclass) THEN
        ALTER TABLE productos ADD CONSTRAINT ck_producto_stock CHECK (stock_actual >= 0 AND stock_minimo >= 0);
    END IF;
END $$;

COMMIT;

-- Revisar y clasificar explicitamente estos productos desde el nuevo contrato:
SELECT id_producto, nombre, iva FROM productos WHERE tratamiento_iva_codigo IS NULL;
