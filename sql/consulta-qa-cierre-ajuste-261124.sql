-- Localiza la prueba autenticada de cierre y ajuste del 24/11/2026.
BEGIN READ ONLY;

WITH cierre_qa AS (
    SELECT c.*
    FROM public.cierres_caja c
    WHERE c.id_caja = 2
      AND c.observacion_cierre = 'ZZ QA CIERRE AJUSTE 261124 cierre con faltante'
), venta_qa AS (
    SELECT v.id_venta, v.id_caja, v.id_usuario, v.id_cliente, v.estado, v.total, v.metodo_pago
    FROM public.ventas v JOIN cierre_qa c ON c.id_caja = v.id_caja
    WHERE v.id_venta = 2
      AND v.observaciones = 'ZZ QA CIERRE AJUSTE 261124 venta transferencia'
), ajuste_qa AS (
    SELECT a.*
    FROM public.ajustes_caja a JOIN venta_qa v ON v.id_venta = a.id_venta AND v.id_caja = a.id_caja
    WHERE a.id_ajuste = 1
      AND a.motivo = 'ZZ QA CIERRE AJUSTE 261124 ajuste contable de transferencia'
), items_qa AS (
    SELECT i.id, i.id_venta, i.id_producto, i.cantidad
    FROM public.items_factura i JOIN venta_qa v ON v.id_venta = i.id_venta
)
SELECT 'cierre' AS registro, c.id_caja AS id,
       to_jsonb(c) || jsonb_build_object('huella', md5(row(c.*)::text)) AS datos
FROM cierre_qa c
UNION ALL
SELECT 'caja', c.id_caja, jsonb_build_object('estado', c.estado_caja, 'cajero', c.id_cajero)
FROM public.cajas c JOIN cierre_qa f ON f.id_caja = c.id_caja
UNION ALL
SELECT 'venta', v.id_venta, to_jsonb(v)
FROM venta_qa v
UNION ALL
SELECT 'ajuste', a.id_ajuste, to_jsonb(a)
    || jsonb_build_object('diferencia', a.importe_ajustado - a.importe_anterior)
FROM ajuste_qa a
UNION ALL
SELECT 'detalle de venta', i.id, to_jsonb(i)
FROM items_qa i
UNION ALL
SELECT 'movimiento de caja', m.id_movimiento, jsonb_build_object('tipo', m.tipo, 'monto', m.monto)
FROM public.movimientos_caja m JOIN cierre_qa c ON c.id_caja = m.id_caja
WHERE m.motivo IN ('ZZ QA CIERRE AJUSTE 261124 entrada', 'ZZ QA CIERRE AJUSTE 261124 salida')
UNION ALL
SELECT 'movimiento de inventario', m.id, jsonb_build_object('tipo', m.tipo, 'cantidad', m.cantidad)
FROM public.movimientos_inventario m JOIN items_qa i ON i.id_producto = m.id_producto
WHERE m.motivo IN ('ZZ QA CIERRE AJUSTE 261124 stock de prueba', 'Venta ID: ' || i.id_venta)
UNION ALL
SELECT 'producto reutilizado', p.id_producto, jsonb_build_object('activo', p.estado, 'stock', p.stock_actual)
FROM public.productos p JOIN items_qa i ON i.id_producto = p.id_producto
WHERE p.nombre = 'ZZ QA PW 261120 A INTERNO'
UNION ALL
SELECT 'cliente reutilizado', c.id_cliente, jsonb_build_object('activo', c.estado)
FROM public.clientes c JOIN venta_qa v ON v.id_cliente = c.id_cliente
WHERE c.documento = '9911242026'
UNION ALL
SELECT 'auditoría del ajuste', a.id, jsonb_build_object('usuario', a.id_usuario, 'fecha', a.fecha, 'accion', a.accion)
FROM public.auditoria a JOIN ajuste_qa j ON a.id_usuario = j.id_usuario
WHERE a.modulo = 'VENTA' AND a.accion = 'AJUSTAR_CERRADA'
  AND a.descripcion LIKE 'Ajuste #' || j.id_ajuste || ', caja #' || j.id_caja || ', venta ' || j.id_venta || ',%'
ORDER BY registro, id;

ROLLBACK;
