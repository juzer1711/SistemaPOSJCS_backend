-- Reparación idempotente de las etiquetas de autorización dañadas al importar.
-- Seleccionar el esquema destino. Usar psql -X -v ON_ERROR_STOP=1 -f y PGCLIENTENCODING=UTF8.
BEGIN;
SET LOCAL lock_timeout = '5s';

UPDATE acciones_modulo a
SET descripcion = etiquetas.correcta
FROM (VALUES
    ('CONSULTA', 'Leer los datos del m?dulo.', 'Leer los datos del módulo.'),
    ('INSERCION', 'Registrar datos en el m?dulo.', 'Registrar datos en el módulo.'),
    ('ACTUALIZACION', 'Modificar datos del m?dulo.', 'Modificar datos del módulo.'),
    ('DELETE', 'Ejecutar operaciones que exijan eliminaci?n.', 'Ejecutar operaciones que exijan eliminación.')
) AS etiquetas(codigo, danada, correcta)
WHERE a.codigo = etiquetas.codigo AND a.descripcion = etiquetas.danada;

UPDATE acciones_modulo a
SET nombre = 'Cambiar método de pago'
FROM modulos m
WHERE a.modulo_id = m.id_modulo AND m.codigo_modulo = 'VENTAS'
    AND a.codigo = 'CAMBIAR_METODO_PAGO' AND a.nombre = 'Cambiar m?todo de pago';

COMMIT;
