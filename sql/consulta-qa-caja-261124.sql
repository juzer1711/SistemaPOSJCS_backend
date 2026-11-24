-- Identifica únicamente el recorrido sintético de Caja–Venta del 24/11/2026.
BEGIN READ ONLY;

WITH venta_qa AS (
    SELECT id_venta, id_caja, id_usuario, id_cliente, estado, total, metodo_pago
    FROM public.ventas
    WHERE id_venta = 1 AND id_caja = 1 AND id_usuario = 1
      AND observaciones = 'ZZ QA CAJA 261124 venta sintetica'
), items_qa AS (
    SELECT i.id, i.id_venta, i.id_producto, i.cantidad
    FROM public.items_factura i JOIN venta_qa v ON v.id_venta = i.id_venta
)
SELECT 'venta' AS registro, v.id_venta AS id,
       jsonb_build_object('caja', v.id_caja, 'usuario', v.id_usuario, 'activa', v.estado,
                          'total', v.total, 'metodo', v.metodo_pago) AS datos
FROM venta_qa v
UNION ALL
SELECT 'caja', c.id_caja, jsonb_build_object('estado', c.estado_caja, 'montoFinal', c.monto_final)
FROM public.cajas c JOIN venta_qa v ON v.id_caja = c.id_caja AND v.id_usuario = c.id_cajero
UNION ALL
SELECT 'item_venta', i.id, jsonb_build_object('producto', i.id_producto, 'cantidad', i.cantidad)
FROM items_qa i
UNION ALL
SELECT 'cliente', c.id_cliente, jsonb_build_object('activo', c.estado)
FROM public.clientes c JOIN venta_qa v ON v.id_cliente = c.id_cliente
WHERE c.documento = '9911242026'
UNION ALL
SELECT 'producto reutilizado', p.id_producto, jsonb_build_object('activo', p.estado, 'stock', p.stock_actual)
FROM public.productos p JOIN items_qa i ON i.id_producto = p.id_producto
WHERE p.nombre = 'ZZ QA PW 261120 A INTERNO'
UNION ALL
SELECT 'movimiento_caja', m.id_movimiento, jsonb_build_object('tipo', m.tipo, 'monto', m.monto)
FROM public.movimientos_caja m JOIN venta_qa v ON v.id_caja = m.id_caja AND v.id_usuario = m.id_usuario
WHERE m.motivo IN ('ZZ QA CAJA 261124 entrada sintetica', 'ZZ QA CAJA 261124 salida sintetica')
UNION ALL
SELECT 'movimiento_inventario', m.id, jsonb_build_object('tipo', m.tipo, 'cantidad', m.cantidad)
FROM public.movimientos_inventario m JOIN items_qa i ON i.id_producto = m.id_producto
WHERE m.motivo IN ('ZZ QA CAJA 261124 stock para venta sintetica', 'Venta ID: ' || i.id_venta)
ORDER BY registro, id;

ROLLBACK;
