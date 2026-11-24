# Política de cierre y ajustes de Caja–Venta

## Cierre operativo

El modelo conserva una fila inmutable por cierre en `cierres_caja`. La transacción bloquea la caja, vuelve a sumar ventas activas y movimientos, y calcula efectivo esperado como fondo inicial + ventas en efectivo + entradas − salidas. Transferencia esperada suma las ventas activas en ese medio. Los dos importes contados son no negativos. Las diferencias son real menos esperado. El monto final real suma ambos importes contados. Se persisten el resultado, la observación, la fecha y el usuario autenticado que ejecutó el cierre.

La observación se exige para `CIERRE_CON_DIFERENCIA`, sea faltante o sobrante, y tiene un límite de 500 caracteres. El cierre con conteos coincidentes usa `CIERRE_OK`. El cierre forzado persiste los esperados, el actor y la fecha como `CIERRE_SIN_CONTEO`. Los importes reales, las diferencias y el monto final real se guardan nulos en ese caso.

## HTTP

| Operación | Autorización | Contrato |
| --- | --- | --- |
| `POST /api/cajas/cerrar` | `CAJAS.CERRAR_PROPIA` | Recibe `efectivoReal`, `transferenciaReal`, `observacion` y el precondicional opcional `cajaActivaId`. Devuelve el DTO de caja con `resultadoCierre`, `observacionCierre` e `idUsuarioCierre`. |
| `POST /api/cajas/cerrar/admin/{id}` | `CAJAS.CIERRE_FORZADO` | Acepta una observación opcional y conserva la respuesta histórica de confirmación. |
| `GET /api/cajas/{id}/cierre` | `CAJAS.CONSULTA_CIERRE` | Devuelve la fotografía persistida. Para un cierre anterior a la migración devuelve `404 CIERRE_HISTORICO_NO_DISPONIBLE`. |
| `GET /api/cajas/{id}/reporte-cierre?page=0&size=20` | `CAJAS.REPORTE_CIERRE` | Devuelve la fotografía y un listado paginado de ajustes separado. Puede incluir ajustes de cajas históricas con la fotografía en nulo. |
| `POST /api/cajas/{id}/ajustes` | `VENTAS.AJUSTAR_CERRADA` | Registra un ajuste y devuelve `201` con el DTO. Admite `ventaId`, `metodoPago`, `importeAjustado`, `motivo` e `impactoEfectivoFisico`. |

Se conserva `401` para autenticación, `403` para permisos y `404 CAJA_NO_ABIERTA` para la consulta propia sin caja. Las ventas sin identificador de caja y sin jornada abierta conservan `409 CAJA_REQUERIDA`. El POS envía el precondicional `cajaActivaId` al registrar y cerrar, de modo que un formulario ligado a la caja anterior recibe `409 CAJA_CERRADA`, incluso si existe una caja nueva. Una observación requerida ausente devuelve `400 OBSERVACION_CIERRE_REQUERIDA`.

Anular, reactivar y cambiar el medio de pago toman el mismo bloqueo de caja que la venta, el movimiento y el cierre. Si la caja está cerrada responden `409 CAJA_CERRADA`. En una caja abierta recomputan subtotales de ventas activas y registran auditoría en la transacción. Abrir crea una caja con ID nuevo. El índice parcial garantiza como máximo una caja abierta por usuario.

Los listados administrativos conservan los importes del DTO existente y muestran el resultado del cierre. El actor y la observación se entregan en la confirmación de cierre propio y en los endpoints específicos de consulta o reporte.

## Corrección posterior al cierre

`MovimientoCaja` describe entradas y salidas de una caja operativa y carece de una referencia de venta y del par anterior/ajustado. `Auditoria` aporta trazabilidad, pero almacena la descripción como texto. Por eso el ajuste usa `ajustes_caja` con claves foráneas, un registro de auditoría transaccional y operaciones exclusivamente de inserción y lectura.

El importe anterior se deriva del último ajuste del mismo alcance y método. El primer ajuste de una venta parte de su importe activo en ese medio, o de cero para una venta inactiva o en otro medio. El primer ajuste general de caja parte de su esperado original, o del subtotal registrado cuando la caja es anterior a la migración. El ajuste vinculado a una venta exige que pertenezca a la caja indicada.

Un ajuste con efecto físico se identifica por `impactoEfectivoFisico` y usa el medio `EFECTIVO`. Representa una operación separada, con el importe del ajuste y su motivo visibles en el reporte. La caja original, la venta y el efectivo de otras cajas conservan sus valores. Toda operación física corresponde a la diferencia entre importe ajustado y anterior. Se incluyen los ajustes en reportes posteriores sin recomputar la fotografía histórica.

## Migración

[caja-cierre-v1.sql](sql/caja-cierre-v1.sql) es aditiva. Agrega las tablas, restricciones, índices y tres acciones de catálogo. Omite concesiones y conserva las filas existentes de cajas y ventas. Antes de ejecutar, confirmar `sistemaposjcs.public`, comprobar cajas abiertas duplicadas, conflictos de nombres y los módulos reales; generar un respaldo verificable y ejecutar el archivo UTF-8 con `psql -X -v ON_ERROR_STOP=1 -f`. Una falla provoca rollback. Los cierres anteriores conservan sus campos legacy y quedan sin fotografía retroactiva.
