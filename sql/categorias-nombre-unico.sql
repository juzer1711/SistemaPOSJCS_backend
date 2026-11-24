-- Revisar duplicados antes de aplicar; no se ejecuta automaticamente.
-- Conserva tabla categorias, IDs y referencias desde productos.
BEGIN;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM categorias WHERE nombre IS NULL OR btrim(nombre) = '') THEN
        RAISE EXCEPTION 'Hay categorias sin nombre; resolver antes de aplicar la restriccion';
    END IF;
    IF EXISTS (SELECT 1 FROM categorias GROUP BY lower(btrim(nombre)) HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Hay nombres de categoria duplicados sin distinguir mayusculas/espacios; revisar asociaciones antes de consolidar';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_categoria_nombre'
            AND conrelid = 'categorias'::regclass) THEN
        ALTER TABLE categorias ADD CONSTRAINT ck_categoria_nombre CHECK (btrim(nombre) <> '');
    END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_categoria_nombre_normalizado ON categorias(lower(btrim(nombre)));
COMMIT;
