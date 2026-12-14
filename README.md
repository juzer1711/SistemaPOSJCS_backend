# Backend Sistema POS

API REST en Java 21 y Spring Boot 4.1.2 con JPA/Hibernate, Spring Security y PostgreSQL 17. Maven Wrapper fija Maven 3.9.11; pom.xml es la fuente de versiones.

## Entorno y ejecución

Requisitos: JDK 21, Docker Desktop/Compose para PostgreSQL local y credenciales Cloudinary para los flujos de logo. Gemini puede deshabilitarse.

Desde esta carpeta:

```powershell
# Solo si todavía no existe .env
Copy-Item .env.example .env
docker compose up -d
docker compose ps
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

No sobrescribir un .env existente. Completar DB_URL (JDBC PostgreSQL), DB_USERNAME, DB_PASSWORD, POSTGRES_DB y POSTGRES_PORT coherentemente. La plantilla tiene valores vacíos: no proporciona una base preconfigurada. El servidor usa el puerto 8080; PostgreSQL se publica solo en 127.0.0.1.

application.properties importa opcionalmente .env desde el directorio de ejecución. Configurar también:

- JWT_SECRET: secreto aleatorio de al menos 32 bytes; JWT_EXPIRATION controla duración.
- CORS_ALLOWED_ORIGINS: orígenes exactos separados por coma. Vite solicita http://localhost:3000; comprobar el puerto efectivo.
- CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY y CLOUDINARY_API_SECRET para logos.
- EMPRESA_BOOTSTRAP_TOKEN: secreto para el alta inicial; no incluir en el bundle frontend.
- EMPRESA_LOGO_NAMESPACE: identificador único por instalación que comparta Cloudinary.
- GEMINI_ENABLED=false si no se usa el asistente; no es necesario activar Gemini para probar CRUD.

No documentar valores reales ni versionar .env o respaldos. Cambiar JWT_SECRET invalida tokens anteriores.

## Persistencia y SQL

PostgreSQL mantiene datos en el volumen postgres_data de Docker. stop detiene sin borrar; down conserva el volumen; down -v borra la base local. No usar eliminación de volúmenes como limpieza del proyecto.

Hibernate usa ddl-auto=update: crea/actualiza estructuras, pero no sustituye migraciones controladas ni elimina automáticamente columnas antiguas. spring.sql.init.mode=always está configurado; no asumir que por ello se aplican scripts ubicados fuera de los recursos de Spring.

El script versionado [sql/modulos-indices.sql](sql/modulos-indices.sql) crea el índice único de nombre de módulo normalizado. Revisar duplicados y aplicar explícitamente cuando corresponda. No existe en esta fuente un scripts/modulos_seed.sql ni una colección Postman versionada.

Las migraciones históricas de retiro de roles, incorporación de codigo_modulo y restricciones de empresa se discutieron fuera de los archivos actuales. Antes de usar una base antigua, inspeccionar su esquema y preparar una migración revisable; no inventar ni asumir su aplicación. El primer usuario y sus permisos administrativos requieren un procedimiento explícito; el registro de empresa no es un alta automática de administrador.

No se copian datos de Supabase al iniciar el contenedor. Una base nueva y una base histórica pueden requerir preparación diferente.

## Arquitectura

Código modular bajo src/main/java/com/sistemaposjcs/sistemaposjcs/modules/:

| Paquete | Responsabilidad |
| --- | --- |
| autenticacion | Login, identidad, logout, JWT y revocación. |
| autorizacion | Reglas de acceso, anotaciones e interceptor. |
| empresa | Registro inicial, perfil y logos. |
| modulos | Catálogo de módulos y disponibilidad de código. |
| reglas | Relación usuario-módulo, matriz y actualización parcial de permisos. |
| usuarios | CRUD, filtros, catálogo de documentos, estado y exportación. |
| productos | Catálogo de productos, tratamientos de IVA, identificación alternativa, selector POS y exportación. |
| categorias | Catálogo asociado a Productos: creación, consulta y actualización de nombres. |

Cada dominio distribuye responsabilidades en controller/, dto/, model/, repository/ y service/ según necesidad. Los controladores devuelven DTOs; los servicios controlan invariantes y transacciones; repositorios implementan persistencia/proyecciones. La configuración común permanece en config y los errores se traducen en GlobalExceptionHandler.

Caja, movimientos de caja, cierres y ajustes residen en `modules/caja`. Venta, sus ítems y el registro y consulta de ventas residen en `modules/ventas`. Los consumidores de reportes y exportaciones usan los tipos y servicios de esos módulos. Las consultas por usuario y por caja y los dos DTOs legacy de solicitud de venta siguen disponibles durante la transición.

Clientes conserva su entidad y validación histórica, pero su controlador, DTO, repositorio y servicio viven en `modules/clientes`. El selector mínimo para POS usa `GET /api/clientes/selector` y requiere `CLIENTES.CONSULTA_SELECTOR`. La migración `sql/clientes-ventas-v1.sql` habilita ventas como `CONSUMIDOR_FINAL` sin cliente artificial y añade `CLIENTES.INSERCION_POS` sin concederla automáticamente.

Inventario, reportes y auditoría conservan su ubicación actual. El [inventario del traslado](../REFACTOR-CAJA-VENTAS.md) documenta las referencias de Caja y Ventas.

## Autenticación y permisos

| Método/ruta | Comportamiento |
| --- | --- |
| POST /api/auth/login | Devuelve JWT en token. |
| GET /api/auth/me | Identidad autenticada. |
| GET /api/auth/permisos | Solo permisos del autenticado; no admite seleccionar otra identidad. |
| POST /api/auth/logout | Revoca el token actual hasta su expiración. |

Usar Authorization: Bearer en solicitudes privadas; no cookies ni roles como mecanismo de autorización. BCrypt almacena hashes; no se devuelven contraseñas ni hashes. El JWT identifica por username y valida usuario activo. La revocación usa jwt_revocados y limpia entradas expiradas al revocar otro token.

Los públicos de esta fase son login, GET /api/empresa y POST /api/empresa (este último exige token de instalación y empresa ausente). CORS se centraliza en SecurityConfig. No añadir @CrossOrigin por controlador ni quitar autenticación para resolver un 401.

@ModuloProtegido y @PermisoRequerido aplican permisos CONSULTA, INSERCION, ACTUALIZACION, REPORTE y DELETE. Los permisos son independientes; ausencia de regla o de concesión deniega acceso. Se aplican a usuarios, módulos, reglas, escrituras de empresa y exportaciones de usuarios. Otros endpoints requieren JWT pero todavía no están todos adaptados a Regla.

## Contratos de usuarios

| Método/ruta | Uso |
| --- | --- |
| GET /api/users | Activos paginados. |
| GET /api/users/inactivos | Inactivos paginados. |
| GET /api/users/search | Filtros search, estado y tipoDocumento; page, size y sort. |
| GET /api/users/{id} | Consulta individual. |
| GET /api/users/tipos-documento | Valores del enum vigente. |
| POST /api/users | Crear; contraseña requerida. |
| PUT /api/users/{id} | Editar; documento inmutable y contraseña opcional. |
| PATCH /api/users/activar/{id} | ACTUALIZACION; devuelve usuario. |
| PATCH /api/users/desactivar/{id} | ACTUALIZACION; respuesta 204. |
| GET /api/export/usuarios/excel o /csv | REPORTE; mismos filtros de búsqueda. |

search admite coincidencias parciales por nombre completo, username, documento y correo, sin distinguir mayúsculas; escapa comodines literales y limita a 150 caracteres. El sort admite campos públicos definidos en UsuarioService y añade ID como desempate. nombreCompleto se traduce a campos persistidos. La paginación común usa 20 por defecto y máximo 100; la UI puede solicitar 10.

Los listados usan UsuarioVista sin cargar el hash. Las escrituras de actualización/estado bloquean la fila en su transacción. Capturar al operador antes de cambiar username/estado propios permite registrar la auditoría; el frontend cierra sesión tras esos cambios propios. Las contraseñas se validan también por límite BCrypt de 72 bytes UTF-8.

Las exportaciones recorren ventanas keyset de 500, sin COUNT por lote; Excel usa SXSSF con ventana de 100 filas. La respuesta final sigue siendo byte[] en memoria: no es streaming HTTP ilimitado.

## Módulos

GET /api/modulos y /search listan con filtros de prefijo por nombre/zona y orden controlado; GET /{idModulo} consulta; POST crea y PUT /{idModulo} edita. GET /api/modulos/disponibilidad-codigo comprueba disponibilidad.

codigoModulo es textual, único e inmutable y vincula permisos. La UI no ofrece eliminar, aunque el backend conserva DELETE /api/modulos/{idModulo}. La disponibilidad anticipada ayuda al formulario; la validación final de unicidad sigue siendo del servidor.

## Matriz de reglas

| Método/ruta | Permiso y función |
| --- | --- |
| GET /api/reglas/matriz | CONSULTA REGLAS; usuarioId obligatorio, moduloId opcional, paginación. |
| GET /api/reglas/usuarios | CONSULTA REGLAS; selector por prefijo username, incluye activos/inactivos. |
| GET /api/reglas/modulos | CONSULTA REGLAS; selector por prefijo nombre/código. |
| PATCH /api/reglas/permisos | ACTUALIZACION REGLAS; guarda una casilla y responde 204. |

Ejemplo sintético de PATCH:

```json
{ "usuarioId": 7, "moduloId": 3, "accion": "CONSULTA", "valor": false }
```

El CRUD previo de /api/reglas se conserva; PUT reemplaza sus valores completos. La matriz usa proyecciones y LEFT JOIN: una relación ausente aparece en false. PATCH materializa la relación con ON CONFLICT DO NOTHING y usa CASE para conservar permisos ajenos a la casilla ante cambios concurrentes.

Crear usuarios/módulos preasigna reglas mediante INSERT ... SELECT con permisos false, sin sobrescribir existentes. La combinación usuario-módulo es única. Estas consultas son específicas de PostgreSQL. El usuario puede revocar sus propios permisos; no existe una excepción oculta para administrador.

## Empresa

Una empresa por instalación. GET /api/empresa es público para personalización; POST requiere X-Empresa-Setup-Token mientras no exista empresa. PUT /api/empresa/{idEmpresa} y POST /api/empresa/logo requieren ACTUALIZACION EMPRESA.

La acción del POST de logo se declara explícitamente como ACTUALIZACION: no exige INSERCION ni CONSULTA. La consulta pública no adquiere permisos administrativos. El frontend protege el acceso a su formulario con CONSULTA y las acciones con ACTUALIZACION; esto no restringe el contenido del GET público.

Las escrituras de datos y logo usan bloqueo pesimista de la misma fila para serializar solicitudes concurrentes de distintas sesiones y preservar el logo/datos ajenos a cada operación. Esto no detecta borradores antiguos de campos editables: entre dos PUT completos prevalece el último que se aplica.

La respuesta de ambas escrituras es EmpresaResponse completa. El PUT acepta los campos de EmpresaRequest, incluido `responsableIva`; no modifica logo ni estado. El logo recibe multipart `file`; elimina el anterior después del commit y compensa el nuevo cuando la transacción hace rollback, incluidos fallos posteriores de auditoría. La limpieza fallida se registra sin convertir un commit exitoso en error; no hay una cola persistente de reintentos de Cloudinary.

El token inicial se introduce manualmente y no se guarda en frontend. Logos Cloudinary limitados a 2 MB, PNG/JPEG y dimensiones verificadas; namespace distingue instalaciones. El perfil se utiliza en presentación y tiquetes; esta fase no implementa facturación electrónica DIAN.

### Condición de responsable de IVA

La entidad Empresa incorpora `responsableIva`, persistido en la columna nullable `responsable_iva` de tipo boolean. `true` significa responsable, `false` no responsable y `null` pendiente de configurar. No se deduce del tamaño del negocio ni se asigna un valor por defecto a instalaciones existentes.

POST y PUT aceptan el campo adicional `responsableIva` como booleano JSON. Durante la transición del frontend es opcional: omitirlo o enviar `null` conserva el dato existente al actualizar y deja pendiente la condición al crear. Enviar `false` sí actualiza el dato; una vez configurado, `null` no permite borrarlo. Por tanto, el PUT admite los nueve campos anteriores más este dato opcional. No hay endpoint fiscal adicional.

GET y las respuestas de registro, actualización y logo incluyen el campo. La lectura sigue siendo pública para personalización; la escritura conserva ACTUALIZACION EMPRESA y el bloqueo de fila. La auditoría incluye el nombre `responsableIva` cuando cambia, sin copiar el payload. No se modifican productos, costos, cálculos de ventas, reportes ni comprobantes en esta etapa.

Ejemplo de propiedad que se añade al cuerpo completo de registro/actualización:

```json
{ "responsableIva": true }
```

Este fragmento no es un PUT completo: los demás campos obligatorios siguen siendo necesarios. El formulario de perfil solicita una selección explícita. Antes de usar esta condición para liquidar impuestos, resolver los registros pendientes y guardar la condición aplicada en cada venta; nunca interpretar `null` como `false`.

Para bases existentes se incluye [sql/empresa-responsable-iva.sql](sql/empresa-responsable-iva.sql), aditivo e idempotente, sin asignar condiciones tributarias a datos previos. Revisarlo y aplicarlo explícitamente; su presencia no acredita que ya se ejecutó. Hibernate puede crear la columna al arrancar con `ddl-auto=update`; el script no se ejecuta automáticamente desde esta carpeta.

Validación de esta ampliación: 45 pruebas seleccionadas sin fallos (EmpresaServiceTest, EmpresaHttpTest, EmpresaRequestValidationTest, CloudinaryEmpresaLogoStorageTest y AutorizacionInterceptorTest). Cubren valores true/false, condición pendiente, conservación ante solicitudes antiguas, auditoría, permisos y conservación al cambiar logo. Son pruebas unitarias y MVC con servicios/identidad simulados; no validan persistencia o migración en PostgreSQL real ni JWT real.

## Productos

Implementación bajo [modules/productos](src/main/java/com/sistemaposjcs/sistemaposjcs/modules/productos): controladores, DTOs, modelo, repositorios y servicios. Se retiraron ProductoController, ProductoService, ProductoRepository, Producto e IVA de sus ubicaciones legacy y el DTO repetitivo ProductoDTO. Ventas, inventario, reportes y asistente importan el modelo nuevo; no se migraron esos dominios ni se cambió su cálculo tributario.

### Reglas y contrato

- Nombre obligatorio hasta 100 caracteres; descripción opcional hasta 500 (se persiste vacía para conservar el esquema legacy).
- Categoría existente obligatoria: `categoriaId` o el adaptador `categoria: {"id": 1}`. Si se envían ambos deben coincidir.
- `codigoInterno` (hasta 50 caracteres), `codigoBarras` (6–20 dígitos) o ambos. Se conservan como texto con ceros iniciales, se recortan extremos y los vacíos se normalizan a null. Cada campo es único, sensible a mayúsculas en el código interno. La base garantiza unicidad ante altas concurrentes; el servicio da anticipadamente 409 en duplicados conocidos.
- La unicidad es independiente por campo: una coincidencia entre campos de productos distintos no autoriza seleccionar arbitrariamente el primero. El selector POS devuelve una página de candidatos; la selección debe ser explícita.
- `costo`: costo unitario de adquisición registrado según factura, con IVA incluido cuando corresponda. No se deduce impuesto de compra usando la tarifa de venta, ni se calcula utilidad contable neta.
- Precio final con IVA incluido cuando aplique, recibido como `precioventa` o su alias `precioVentaConIva`. La respuesta conserva `precioventa` para consumidores actuales. Ambos importes son obligatorios, positivos, con máximo 17 enteros y 2 decimales. El frontend envía su representación decimal como texto y Jackson la convierte a BigDecimal sin pasar por coma flotante.
- `tratamientoIvaCodigo`: referencia al catálogo controlado. UNIDAD es la única unidad de medida; cantidades y stock siguen siendo enteros. La condición responsableIva de Empresa no modifica la clasificación del producto.
- El servidor fija estado activo y existencias cero en el alta; no acepta ID, base calculada, estado ni stock actual desde el payload. Stock inicial se registra por el flujo de inventario. `stockMinimo` es opcional en el alta (cero por defecto) y se edita mediante su PATCH específico; no sobrescribe stock ni estado en el PUT general.
- Escrituras de catálogo, estado y mínimo usan transacción y bloqueo de fila. DynamicUpdate limita la escritura a campos modificados para evitar sobrescribir existencias al editar catálogo. No sustituye la futura transacción/concurrencia del flujo completo de Venta e Inventario. Un fallo de auditoría no se oculta.
- Un PUT legacy que omite `codigoInterno` conserva el existente; enviar cadena vacía lo retira si queda otro identificador válido. Siempre se exige al menos un identificador en el request completo.

Ejemplo sintético de creación/edición:

```json
{
  "nombre": "Cuaderno cuadriculado",
  "categoriaId": 1,
  "codigoInterno": "PAP-001",
  "codigoBarras": null,
  "descripcion": "Cuaderno de 100 hojas",
  "costo": 7000.00,
  "precioVentaConIva": 11900.00,
  "tratamientoIvaCodigo": "GRAVADO_19"
}
```

La categoría del ejemplo debe existir. ProductoResponse conserva `categoria: {id, nombre}`, los nombres legacy de precios e IVA y agrega código interno, unidad y `tratamientoIva` (codigo, descripcion, naturaleza, porcentaje). No expone entidades JPA. Listados usan ProductoVista; el selector POS usa ProductoVentaVista sin seleccionar costo. Las asociaciones se proyectan en la consulta, y el detalle utiliza EntityGraph. Estas consultas tienen prueba PostgreSQL optativa; no se han medido planes ni añadido índices de búsqueda por intuición.

### Tratamientos tributarios y transición

`tratamientos_iva` contiene GRAVADO_19 (19.00 %), GRAVADO_5 (5.00 %), EXENTO_0 (0.00 %) y EXCLUIDO (porcentaje null, naturaleza diferente). No hay CRUD público del catálogo; la entidad es inmutable para Hibernate y el repositorio no expone escrituras. Cambios tributarios se versionan mediante nuevos códigos revisados; no modificar ni borrar referencias utilizadas. Esto no impide modificaciones manuales por un administrador SQL.

El enum `IVA` permanece como espejo de compatibilidad para Ventas y otros consumidores; se asigna desde el tratamiento seleccionado. Un request legacy con IVA_19/IVA_5 se resuelve contra el catálogo. Si se envían tratamiento y enum deben ser compatibles. **Una alta con solo IVA_0 se rechaza** porque no identifica exento/excluido; debe enviar tratamientoIvaCodigo. El formulario modular envía el código del tratamiento seleccionado al configurar la clasificación.

Los IVA_0 históricos conservan tratamiento null hasta clasificación explícita; el PUT permite mantener esa condición previa, pero nunca la inventa en un alta. Un tratamiento configurado no se borra cuando el formulario legacy omite su código y conserva el mismo IVA. Las referencias inactivas se pueden conservar al editar otros datos, pero no asignar nuevamente.

Se conserva el cálculo de base unitaria con BigDecimal, 2 decimales y HALF_UP: precio / (1 + fracción). Por ejemplo, 11900 al 19 % produce base 10000. No se aplicó aún responsableIva de Empresa al flujo de ventas ni se cambió su política histórica de redondeo, datos del detalle o comprobantes; esa integración corresponde al siguiente alcance.

### Rutas y permisos

| Método/ruta | Permiso |
| --- | --- |
| GET /api/productos, /inactivos, /search, /{id} | CONSULTA PRODUCTOS. |
| POST /api/productos | INSERCION PRODUCTOS; conserva respuesta 200. |
| PUT /api/productos/{id} | ACTUALIZACION PRODUCTOS. |
| PATCH /api/productos/activar/{id} y /desactivar/{id} | ACTUALIZACION PRODUCTOS. |
| PUT /api/productos/activar/{id} y DELETE /api/productos/desactivar/{id} | Adaptadores legacy; ACTUALIZACION PRODUCTOS, sin exigir DELETE. |
| PATCH /api/productos/{id}/stock-minimo?stockMinimo=... | ACTUALIZACION PRODUCTOS. |
| GET /api/productos/tratamientos-iva y /categorias | CONSULTA PRODUCTOS. |
| GET /api/productos/opciones/crear | INSERCION PRODUCTOS; categorías y tratamientos, sin exigir CONSULTA. |
| GET /api/productos/opciones/editar | ACTUALIZACION PRODUCTOS; mismas opciones, sin exigir CONSULTA. |
| GET /api/productos/para-venta | INSERCION VENTAS; solo activos, sin costo. |
| GET /api/export/productos/excel y /csv | REPORTE PRODUCTOS, independiente de CONSULTA. |

Las concesiones se configuran con los códigos de módulo PRODUCTOS y VENTAS; no se crean privilegios automáticamente. Las rutas administrativas que antes solo exigían JWT ahora pueden responder 403. El POS frontend consulta /para-venta. Su DTO incluye stockMinimo e ivaPorcentaje (fracción legacy, por ejemplo 0.19) para conservar el aviso de stock y los importes del carrito. No se concede permiso de catálogo implícito a quien puede vender. Categorías reside en su propio dominio y utiliza PRODUCTOS como módulo de permisos; consultar opciones no otorga permiso para crear ni renombrar categorías.

Filtros: search parcial por nombre, descripción y ambos códigos (máximo 150, comodines literales escapados), categoria por ID y estado. Paginación con máximo 100, orden por nombre por defecto e ID como desempate. Sort permitido: idProducto, nombre, categoria, codigoBarras, codigoInterno, descripcion, costo, precioventa/precioVentaConIva, precioSinIva, stockActual, stockMinimo y estado.

Exportaciones trasladadas a ProductoExportService/Controller, conservando las rutas y las primeras doce columnas, y añadiendo código interno, unidad y tratamiento. Recorren proyecciones por keyset de 500 sin COUNT por lote. Excel utiliza SXSSF con ventana de 100 y conserva tipos numéricos; CSV escapa delimitadores/comillas y neutraliza fórmulas. La respuesta byte[] final sigue en memoria: no es streaming HTTP ilimitado.

### Preparación de la base y pruebas

Revisar [sql/productos-dominio.sql](sql/productos-dominio.sql) sobre una copia aislada **antes de arrancar Hibernate con ddl-auto=update en una base existente**. Verifica longitudes, importes y stock antes de cambiar tipos; no redondea silenciosamente precios incompatibles. Agrega columnas, restricciones y el catálogo, permite barcode null y clasifica solo IVA_19/IVA_5. IVA_0 queda pendiente. Ejecutarlo nuevamente no sobrescribe clasificaciones existentes ni tarifas. Revisar incompatibilidades del catálogo antes de reutilizar una tabla preexistente.

Si Hibernate ya creó las tablas, el script añade el CHECK tributario que falte y reutiliza una clave foránea válida entre las mismas columnas, incluido un nombre generado. Antes de aplicar el script, revisar cardinalidad, duplicados de ambos códigos, nombres y valores monetarios incompatibles, y si los códigos tributarios existentes coinciden con el catálogo esperado. En una instalación activa, ejecutar primero productos-dominio.sql y luego categorias-nombre-unico.sql con parada ante errores y verificar los cambios con consultas de lectura.

El script está orientado a una instalación que ya tiene productos/categorías. En una base completamente vacía, Hibernate debe crear primero el esquema, sin habilitar operaciones de negocio; detener la aplicación y aplicar el script antes de utilizar el catálogo. `ddl-auto=update` no siembra tarifas ni garantiza retirar el NOT NULL antiguo de barcode. El archivo no se ejecuta automáticamente ni se ha aplicado a la base de la instalación durante este trabajo.

Pruebas reproducibles:

```powershell
.\mvnw.cmd "-Dtest=ProductoServiceTest,ProductoHttpTest,ProductoExportServiceTest,ProductoRepositoryPostgresTest" test
.\mvnw.cmd "-Dtest=*Test,!*PostgresTest" clean test
```

Las pruebas seleccionadas de Productos verificaron 33 casos unitarios/MVC sin fallos; una prueba PostgreSQL quedó omitida por ausencia de POS_TEST_DB_URL. Después se ejecutó compilación limpia y 142 pruebas unitarias/HTTP del backend sin fallos, excluyendo las optativas PostgreSQL y el arranque integral del contexto. [ProductoRepositoryPostgresTest](src/test/java/com/sistemaposjcs/sistemaposjcs/modules/productos/repository/ProductoRepositoryPostgresTest.java) crea un esquema aleatorio aislado con 520 productos sintéticos, aplica dos veces la migración y verifica proyecciones, búsqueda literal, selector sin costo y exportación sin COUNT. Solo usa POS_TEST_DB_*; no usa .env. Hasta ejecutarla no afirmar validación real de la migración, SQL o bloqueos, ni flujo HTTP autenticado con JWT real.

ProductoHttpPostgresTest ejecuta Spring Boot en un puerto local aleatorio, aplica ambos scripts en un esquema descartable y valida el catálogo por HTTP con sesiones JWT reales. Las cuentas y permisos de prueba existen solo dentro de ese esquema. Requiere POS_TEST_DB_* apuntando a un PostgreSQL de pruebas. Ejecutar con .\mvnw.cmd "-Dtest=ProductoHttpPostgresTest,ProductoRepositoryPostgresTest" test. Esta prueba cubre el contrato del servidor, incluida la descarga y lectura de CSV y XLSX. Para validar la instalación se necesita además su propio recorrido autenticado en navegador.

## Categorías

Código bajo [modules/categorias](src/main/java/com/sistemaposjcs/sistemaposjcs/modules/categorias), con controller, dto, model, repository y service. Se retiraron las clases legacy Categoria, CategoriaRepository, CategoriaService, CategoriaController y CategoriaDTO; Productos y sus pruebas importan el dominio nuevo. Se mantiene la tabla `categorias`, sus IDs y la FK de productos.

Solo se admite nombre obligatorio, hasta 255 caracteres (longitud existente de la columna). Las escrituras recortan espacios en extremos y comprueban unicidad sin distinguir mayúsculas ni espacios extremos. No se agregan estado, eliminación, jerarquías ni exportaciones. Renombrar conserva el ID y no reescribe productos. Un nombre repetido devuelve 409; entrada inválida 400; ID inexistente 404. PUT bloquea la fila y audita únicamente cambios reales dentro de su transacción; los fallos de auditoría no se ocultan.

| Método/ruta | Contrato y permiso |
| --- | --- |
| GET /api/categorias | Lista ordenada por nombre e ID para selectores; CONSULTA PRODUCTOS. |
| GET /api/categorias/{id} | Consulta individual; CONSULTA PRODUCTOS. |
| GET /api/categorias/search | Búsqueda paginada por nombre; CONSULTA PRODUCTOS. |
| POST /api/categorias | Crear con INSERCION PRODUCTOS; respuesta 200 conservada. |
| PUT /api/categorias/{id} | Renombrar con ACTUALIZACION PRODUCTOS. |

El cuerpo de POST/PUT es `{"nombre":"Papelería"}`. ID y otros campos recibidos no se copian. CategoriaResponse devuelve `id`, `nombre` y el alias `idCategoria` para conservar tanto el listado que consume el selector legacy como las escrituras anteriores que devolvían `id`. La categoría anidada en ProductoResponse sigue devolviendo `{id,nombre}`.

La búsqueda paginada es una ruta adicional: no convierte la lista legacy en Page. Acepta search parcial de hasta 150 caracteres con comodines literales escapados y page/size/sort. Tamaño máximo 100; sort permitido nombre, id o alias idCategoria, con ID como desempate. Los filtros de Productos continúan usando el ID de categoría, incluso después de renombrarla.

Categorías es un catálogo asociado al módulo de permisos PRODUCTOS, sin introducir un módulo CATEGORIAS ni concesiones implícitas. Crear y actualizar no requieren CONSULTA. Un formulario de Producto con permiso de escritura independiente puede cargar sus opciones mediante `/api/productos/opciones/crear` o `/editar`; tener permiso para actualizar un producto no concede crear categorías. El frontend modular comparte estos permisos y conserva el borrador de producto al gestionar una categoría.

Para garantizar unicidad normalizada también ante solicitudes concurrentes, revisar y aplicar explícitamente [sql/categorias-nombre-unico.sql](sql/categorias-nombre-unico.sql). El script se detiene ante nombres vacíos o duplicados existentes y no borra/consolida categorías ni modifica asociaciones. Hibernate no crea por sí solo el índice funcional. El script no se ejecutó sobre la instalación durante este trabajo.

Validación reproducible (unitarias/MVC, sin JWT ni PostgreSQL reales):

```powershell
.\mvnw.cmd "-Dtest=CategoriaServiceTest,CategoriaHttpTest,ProductoServiceTest,ProductoHttpTest" clean test
```

Se ejecutaron 48 pruebas seleccionadas de Categorías y Productos sin fallos tras compilación limpia. La prueba optativa ProductoRepositoryPostgresTest también aplica dos veces el script de categorías, verifica el rechazo de duplicados normalizados y la consulta del repositorio nuevo. Requiere POS_TEST_DB_* y usa únicamente un esquema aleatorio aislado; su compilación no acredita ejecución real.

## Errores y rendimiento

Errores JSON con status, error, message y path; validación agrega field/fieldErrors según el caso. 400 para entrada inválida, 401 para autenticación, 403 para autorización, 404 para inexistentes y 409 para conflictos. No exponer SQL o secretos.

Aplicar filtros y orden en servidor, evitar N+1 y seleccionar campos necesarios. No asegurar rendimiento por usar paginación: medir consultas reales y COUNT con EXPLAIN (ANALYZE, BUFFERS) antes de incorporar índices. Búsqueda parcial de usuarios y búsqueda por prefijo de otros dominios son contratos distintos.

## Pruebas y estado de validación

Maven muestra deprecaciones y advertencias de tipos genéricos (`unchecked` y `rawtypes`) mediante la configuración del compilador. Corregir su causa sin ocultarlas globalmente. Estos diagnósticos de javac no sustituyen los del panel de Problemas de VS Code, que puede incluir análisis de nulabilidad y avisos de extensiones.

Tras cambiar pom.xml, actualizar la configuración Java del proyecto en VS Code para renovar el classpath y los diagnósticos del editor. La actualización de Maven por consola no confirma que el servidor de lenguaje ya haya importado esos cambios. Los órdenes estáticos de módulos y auditoría usan TypedPropertyPath; los campos recibidos por API siguen siendo textuales y se validan en cada dominio.

Para comprobar compilación limpia y pruebas sin iniciar Spring contra servicios reales: `.\mvnw.cmd "-Dtest=*Test,!UsuarioRepositoryPostgresTest" clean test`. El patrón excluye tanto la prueba PostgreSQL opcional como `SistemaposjcsApplicationTests`; no acredita el arranque integral del contexto. Los logs de fallos simulados y el aviso de la JVM sobre CDS durante instrumentación Mockito no equivalen a advertencias de compilación.

El refactor de perfil de empresa del 6 de noviembre verificó 40 pruebas seleccionadas de empresa, autorización y autenticación sin fallos. Incluyen MockMvc con identidad/servicios simulados, validación de imágenes reales en memoria con Cloudinary simulado y callbacks de commit/rollback simulados. No prueban los bloqueos en PostgreSQL real ni un flujo HTTP con JWT y Cloudinary reales. Ejecución reproducible:

```powershell
.\mvnw.cmd "-Dtest=EmpresaServiceTest,EmpresaHttpTest,EmpresaRequestValidationTest,CloudinaryEmpresaLogoStorageTest,AutorizacionInterceptorTest,AuthServiceTest,AuthControllerTest,JwtTokenRevocationServiceTest" test
```

```powershell
.\mvnw.cmd test
.\mvnw.cmd clean verify
git diff --check
```

La prueba opcional UsuarioRepositoryPostgresTest se activa con POS_TEST_DB_URL, POS_TEST_DB_USER y POS_TEST_DB_PASSWORD. Crea y elimina un esquema aislado con 520 usuarios sintéticos; requiere una base de prueba con permisos para crear esquemas. No colocar secretos en comandos publicados o documentación.

La fase de usuarios registró el 3 de noviembre 57 pruebas seleccionadas sin fallos, incluida esa prueba real de PostgreSQL. Las pruebas MockMvc y de servicios usan dobles; las del navegador usaron una API simulada. No afirmar validación integral de JWT/servicios reales ni garantía de que una base nueva esté aprovisionada.

Leer [AGENTS](AGENTS.md) y la [skill técnica](.cursorrules/backend-pos-architect/SKILL.md). La separación futura de repositorios no se ejecuta por estas instrucciones.

## Autorización por acciones

La migración [autorizacion-acciones-v1.sql](sql/autorizacion-acciones-v1.sql) controla el esquema de acciones. Ejecutarla explícitamente sobre el PostgreSQL revisado con respaldo y psql -X -v ON_ERROR_STOP=1. La migración valida códigos de módulos y duplicados, conserva reglas como está y copia los cinco valores por relación, incluidos los false. Una repetición omite parejas existentes y no actualiza concesiones. Los FK usan borrado en cascada solo cuando la aplicación elimina deliberadamente el usuario o módulo propietario.

Usar archivos UTF-8 con `psql -f` y `PGCLIENTENCODING=UTF8` para conservar los acentos. En una instalación que ya guardó signos `?` en las etiquetas, [autorizacion-etiquetas-utf8.sql](sql/autorizacion-etiquetas-utf8.sql) corrige las variantes dañadas conocidas en el esquema seleccionado. Preserva IDs, códigos, estado y concesiones.

El catálogo activo y permisos_usuario_accion pasan a ser la autoridad cuando se encuentran ambas tablas. Antes de instalar la migración, las cinco acciones siguen consultando reglas y las específicas se deniegan. Se recomienda migrar antes de desplegar el backend y no ejecutar a la vez instancias nuevas y antiguas que escriban permisos. Después de migrar, las escrituras generales de la API actualizan también reglas dentro de la misma transacción. Las específicas solo modifican una fila del catálogo de concesiones. Una fila ausente o concedida=false deniega; la desactivación de una acción también deniega. La API antigua de reglas conserva los cinco campos y la eliminación de una regla legacy revoca sus cinco acciones sin modificar las específicas.

- GET /api/reglas/matriz conserva la página y añade acciones por fila con codigo, nombre, descripcion y concedida.
- GET /api/reglas/modulos/{moduloId}/acciones enumera el catálogo activo del módulo.
- PATCH /api/reglas/permisos acepta {"usuarioId":1,"moduloId":2,"accion":"ABRIR_PROPIA","valor":true}. Los IDs deben existir y pertenecer a la acción indicada. Devuelve 204 al guardar y 400 si el código no está activo en ese módulo.
- GET /api/auth/permisos conserva los booleanos y añade acciones como lista de códigos concedidos de la identidad autenticada. No recibe ID de usuario.

Categorías sigue usando PRODUCTOS. Los módulos existentes CATEGORIAS, MOVIMIENTOS_CAJA y los demás códigos históricos conservan su migración general; los movimientos operativos se autorizan con CAJAS.REGISTRAR_MOVIMIENTO. La presencia de un código histórico de roles no introduce roles. Los GET públicos de personalización y el bootstrap de Empresa conservan su contrato.

CAJAS autoriza lectura propia con CONSULTA_PROPIA, lectura administrativa e historial de movimientos y ventas por caja con CONSULTA_ADMINISTRATIVA, cierre propio con CERRAR_PROPIA, cierre ajeno con CIERRE_FORZADO y exportaciones con REPORTE. GET /api/cajas/activa deriva la identidad y devuelve 404 si no hay caja. El alias /api/cajas/{idUsuario}/activa solo acepta al propietario. POST /api/cajas/abrir usa ABRIR_PROPIA cuando se omite el ID o coincide con la sesión y ABRIR_DELEGADA si se selecciona otro cajero. El operador siempre procede de la sesión. Venta usa REGISTRAR, ANULAR, REACTIVAR, CAMBIAR_METODO_PAGO y las acciones generales CONSULTA y REPORTE. Su selector de productos conserva INSERCION como alternativa de lectura durante la transición; esa alternativa no autoriza registrar una venta. El POS sigue necesitando CLIENTES.CONSULTA para su selector legacy.

Conceder las nuevas acciones explícitamente en la matriz antes de habilitar Caja y el POS para una identidad. La migración no las asigna.

### Caja activa y cuadre

- `GET /api/cajas/activa` exige `CAJAS.CONSULTA_PROPIA`. Con permiso y sin caja abierta devuelve `404` con `code: "CAJA_NO_ABIERTA"`.
- `POST /api/ventas` exige `VENTAS.REGISTRAR`. Una solicitud válida sin caja abierta devuelve `409` con `code: "CAJA_REQUERIDA"`. Ambas respuestas conservan los campos `status`, `error`, `message` y `path`.
- `totalEfectivo` y `totalTransferencia` conservan los subtotales de ventas. Los campos `efectivoEsperado` y `transferenciaEsperada` del DTO representan el cuadre. El esperado de efectivo suma fondo, ventas activas en efectivo y entradas, y resta salidas. El esperado de transferencia suma ventas activas en transferencia. Ambos suman el total de venta sin incorporar cambio ni monto recibido.
- Aplicar [caja-cierre-v1.sql](sql/caja-cierre-v1.sql) según el [contrato de cierre y ajustes](CAJA-CIERRE.md) antes de operar la nueva política. Los nuevos cierres guardan una fotografía inmutable con actor, observación y resultado. El cierre contado admite diferencias con observación. El cierre forzado conserva los esperados con el conteo y las diferencias nulos.
- Las operaciones directas sobre cajas cerradas devuelven `409 CAJA_CERRADA`. Los ajustes posteriores se registran por separado y aparecen en el reporte de cierre. Los cierres anteriores a la migración conservan sus datos originales.

La [consulta de Caja–Venta de QA](sql/consulta-qa-caja-261124.sql) identifica los registros sintéticos del 24/11/2026 por el marcador de la venta y sus relaciones. Ejecuta únicamente lecturas.
