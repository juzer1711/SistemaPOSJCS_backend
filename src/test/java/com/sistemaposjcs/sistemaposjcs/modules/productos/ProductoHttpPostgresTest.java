package com.sistemaposjcs.sistemaposjcs.modules.productos;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.*;
import java.util.concurrent.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

/** HTTP real y JWT real en un esquema aleatorio de un PostgreSQL descartable. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.location=optional:classpath:/catalogo-http-test.properties", "spring.jpa.hibernate.ddl-auto=create", "gemini.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
        "app.cors.allowed-origins=http://localhost:3000", "server.address=127.0.0.1",
        "cloudinary.cloud-name=isolated", "cloudinary.api-key=isolated", "cloudinary.api-secret=isolated"
})
@EnabledIfEnvironmentVariable(named = "POS_TEST_DB_URL", matches = ".+")
class ProductoHttpPostgresTest {
    private static final String DB_URL = System.getenv("POS_TEST_DB_URL");
    private static final String USER = System.getenv("POS_TEST_DB_USER");
    private static final String PASSWORD = System.getenv("POS_TEST_DB_PASSWORD");
    private static final String SCHEMA = "catalogo_http_" + UUID.randomUUID().toString().replace("-", "");
    private static final String LOGIN_PASSWORD = UUID.randomUUID().toString();
    private static final JsonMapper JSON = new JsonMapper();
    private final HttpClient client = HttpClient.newHttpClient();
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    @DynamicPropertySource
    static void setup(DynamicPropertyRegistry config) throws Exception {
        try (var connection = DriverManager.getConnection(DB_URL, USER, PASSWORD);
             var stmt = connection.createStatement()) {
            stmt.execute("create schema " + SCHEMA);
        }
        config.add("spring.datasource.url", () -> DB_URL + (DB_URL.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA);
        config.add("spring.datasource.username", () -> USER);
        config.add("spring.datasource.password", () -> PASSWORD);
        config.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        String jwtKey = UUID.randomUUID().toString() + UUID.randomUUID();
        config.add("JWT_SECRET", () -> jwtKey);
    }

    @AfterAll
    static void dropTestSchema() throws Exception {
        try (var connection = DriverManager.getConnection(DB_URL, USER, PASSWORD);
             var stmt = connection.createStatement()) {
            stmt.execute("drop schema if exists " + SCHEMA + " cascade");
        }
    }

    @Test
    void administraCatalogoConJwtPostgresqlYPermisosIndependientes() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection(); var stmt = connection.createStatement()) {
            stmt.execute(Files.readString(Path.of("sql/productos-dominio.sql")));
            stmt.execute(Files.readString(Path.of("sql/categorias-nombre-unico.sql")));
        }
        var productos = modulo("PRODUCTOS");
        var ventas = modulo("VENTAS");
        var inventario = modulo("INVENTARIO");
        var seguridad = modulo("REGLAS");
        var cajas = modulo("CAJAS");
        for (String codigo : List.of("EMPRESA","MODULOS","USUARIOS","CATEGORIAS","CLIENTES",
                "MOVIMIENTOS_CAJA","REPORTES","AUDITORIA")) modulo(codigo);
        var admin = cuenta("operador_test", "900001");
        var lector = cuenta("consulta_test", "900002");
        var vendedor = cuenta("ventas_test", "900003");
        var reportero = cuenta("reporte_test", "900004");
        var creador = cuenta("insercion_test", "900005");
        var editor = cuenta("actualizacion_test", "900006");
        reglas(admin, productos, true, true, true, true);
        reglas(admin, ventas, false, true, false, false);
        reglas(admin, inventario, false, true, false, false);
        reglas(lector, productos, true, false, false, false);
        reglas(vendedor, ventas, false, true, false, false);
        reglas(reportero, productos, false, false, false, true);
        reglas(creador, productos, false, true, false, false);
        reglas(editor, productos, false, false, true, false);

        reglas(admin, seguridad, true, false, true, false);
        reglas(admin, cajas, true, true, true, true);
        try (var connection = jdbc.getDataSource().getConnection(); var stmt = connection.createStatement()) {
            stmt.execute(Files.readString(Path.of("sql/autorizacion-acciones-v1.sql")));
            stmt.execute(Files.readString(Path.of("sql/caja-cierre-v1.sql")));
        }
        var jwt = login("operador_test");
        request("GET", "/cajas/activa", null, null, 401);
        request("GET", "/cajas/activa", jwt, null, 403);
        request("PATCH", "/reglas/permisos", jwt, Map.of("usuarioId",admin,"moduloId",cajas,
                "accion","CONSULTA_PROPIA","valor",true), 204);
        assertEquals("CAJA_NO_ABIERTA", get("GET", "/cajas/activa", jwt, null, 404).path("code").stringValue());
        request("GET", "/cajas/" + lector + "/activa", jwt, null, 403);
        request("POST", "/cajas/abrir", jwt, Map.of("idUsuario",lector,"montoInicial",100), 403);
        var matriz = get("GET", "/reglas/matriz?usuarioId=" + admin + "&moduloId=" + cajas, jwt, null, 200);
        assertEquals(14, matriz.path("content").get(0).path("acciones").size());
        var propios = get("GET", "/auth/permisos", jwt, null, 200);
        assertTrue(java.util.stream.StreamSupport.stream(propios.spliterator(), false)
                .filter(r -> "CAJAS".equals(r.path("codigoModulo").stringValue()))
                .flatMap(r -> java.util.stream.StreamSupport.stream(r.path("acciones").spliterator(), false))
                .anyMatch(a -> "CONSULTA_PROPIA".equals(a.stringValue())));
        var jwtLector = login("consulta_test");
        var jwtVentas = login("ventas_test");
        var jwtReporte = login("reporte_test");
        var jwtCreador = login("insercion_test");
        var jwtEditor = login("actualizacion_test");
        request("GET", "/productos/search", null, null, 401);
        request("GET", "/productos/opciones/crear", jwtCreador, null, 200);
        request("GET", "/productos/opciones/editar", jwtEditor, null, 200);
        request("GET", "/productos/search", jwtCreador, null, 403);
        request("GET", "/productos/search", jwtEditor, null, 403);
        request("GET", "/productos/search", jwtLector, null, 200);
        request("GET", "/productos/9223372036854775807", jwt, null, 404);

        var cat = get("POST", "/categorias", jwtCreador, Map.of("nombre", "CAT PRUEBA"), 200);
        var categoria = cat.path("id").asLong();
        assertEquals(categoria, cat.path("idCategoria").asLong());
        request("POST", "/categorias", jwt, Map.of("nombre", "  Cat Prueba "), 409);
        request("PUT", "/categorias/" + categoria, jwtLector, Map.of("nombre", "Denegada"), 403);

        var interno = producto("PRUEBA A", categoria, "000-A", "", "GRAVADO_19");
        var barras = producto("PRUEBA B", categoria, "", "00000123", "GRAVADO_5");
        var ambos = producto("PRUEBA C", categoria, "000-C", "00000124", "EXENTO_0");
        assertProducto(interno, jwtCreador, "100", 0);
        assertProducto(barras, jwt, "113.33", 0);
        var id = assertProducto(ambos, jwt, "119", 0);
        assertProducto(producto("PRUEBA D", categoria, "000-D", "", "EXCLUIDO"), jwt, "119", 0);

        var error = get("POST", "/productos", jwt, producto("Vacío", categoria, "", "", "EXENTO_0"), 400);
        assertTrue(error.path("fieldErrors").has("identificacionValida"));
        request("POST", "/productos", jwt, interno, 409);
        request("POST", "/productos", jwt, barras, 409);
        request("POST", "/productos", jwtLector, interno, 403);
        request("PATCH", "/productos/desactivar/" + id, jwtLector, null, 403);
        request("GET", "/export/productos/csv", jwtLector, null, 403);
        request("GET", "/productos/para-venta", jwtLector, null, 403);
        request("GET", "/productos/search", jwtVentas, null, 403);
        var venta = get("GET", "/productos/para-venta?search=00000124", jwtVentas, null, 200).path("content").get(0);
        assertEquals(id, venta.path("idProducto").asLong());
        assertFalse(venta.has("costo"));
        assertTrue(venta.has("stockMinimo"));

        request("POST", "/inventario/entrada", jwt, Map.of("idProducto", id, "cantidad", 7, "motivo", "PRUEBA"), 200);
        request("PATCH", "/productos/desactivar/" + id, jwtEditor, null, 204);
        ambos.put("nombre", "PRUEBA C EDITADO");
        ambos.put("stockActual", 500);
        ambos.put("estado", true);
        request("PUT", "/productos/" + id, jwtEditor, ambos, 200);
        request("PATCH", "/productos/" + id + "/stock-minimo?stockMinimo=3", jwtEditor, null, 200);
        request("PATCH", "/productos/" + id + "/stock-minimo?stockMinimo=1.5", jwt, null, 400);

        // Simula el dato de un IVA_0 histórico en un producto sintético dado de alta por HTTP.
        jdbc.update("update productos set tratamiento_iva_codigo=null where id_producto=?", id);
        assertTrue(get("GET", "/productos/" + id, jwt, null, 200).path("tratamientoIva").isNull());
        ambos.remove("tratamientoIvaCodigo");
        assertTrue(get("PUT", "/productos/" + id, jwt, ambos, 200).path("tratamientoIva").isNull());
        ambos.put("tratamientoIvaCodigo", "EXCLUIDO");
        request("PUT", "/productos/" + id, jwt, ambos, 200);

        get("PUT", "/categorias/" + categoria, jwtEditor, Map.of("nombre", "CAT RENOMBRADA"), 200);
        var guardado = get("GET", "/productos/" + id, jwt, null, 200);
        assertEquals("PRUEBA C EDITADO", guardado.path("nombre").stringValue());
        assertEquals(categoria, guardado.path("categoria").path("id").asLong());
        assertEquals("CAT RENOMBRADA", guardado.path("categoria").path("nombre").stringValue());
        assertEquals("EXCLUIDO", guardado.path("tratamientoIva").path("codigo").stringValue());
        assertEquals(7, guardado.path("stockActual").asInt());
        assertEquals(3, guardado.path("stockMinimo").asInt());
        assertFalse(guardado.path("estado").asBoolean());
        assertEquals("000-C", guardado.path("codigoInterno").stringValue());
        assertEquals("00000124", guardado.path("codigoBarras").stringValue());

        var activas = get("GET", "/productos/search?categoria=" + categoria + "&estado=true&sort=nombre,desc&size=1&page=1", jwt, null, 200);
        assertEquals(3, activas.path("totalElements").asInt());
        assertEquals("PRUEBA B", activas.path("content").get(0).path("nombre").stringValue());
        assertEquals(1, get("GET", "/categorias/search?search=RENOMBRADA", jwt, null, 200).path("totalElements").asInt());
        assertEquals(categoria, get("GET", "/categorias/" + categoria, jwt, null, 200).path("id").asLong());
        assertEquals(1, get("GET", "/productos/search?search=EDITADO", jwt, null, 200).path("totalElements").asInt());
        assertEquals(1, get("GET", "/productos/search?search=000-C", jwt, null, 200).path("totalElements").asInt());
        var filtro = "?search=00000124&categoria=" + categoria + "&estado=false";
        assertEquals(1, get("GET", "/productos/search" + filtro, jwt, null, 200).path("totalElements").asInt());
        var csv = new String(request("GET", "/export/productos/csv" + filtro, jwtReporte, null, 200).body(), StandardCharsets.UTF_8);
        assertEquals(2, csv.lines().count());
        assertTrue(csv.contains("00000124") && csv.contains("CAT RENOMBRADA"));
        assertFalse(csv.contains("PRUEBA A"));
        var archivo = request("GET", "/export/productos/excel" + filtro, jwtReporte, null, 200).body();
        try (var excel = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            assertEquals(2, excel.getSheetAt(0).getPhysicalNumberOfRows());
            assertEquals("00000124", excel.getSheetAt(0).getRow(1).getCell(3).getStringCellValue());
        }
        request("PATCH", "/productos/activar/" + id, jwtEditor, null, 200);
        assertTrue(Boolean.TRUE.equals(jdbc.queryForObject("select estado from productos where id_producto=?", Boolean.class, id)));
        assertEquals(4, jdbc.queryForObject("select count(*) from productos", Integer.class));
        assertTrue(jdbc.queryForObject("select count(*) from auditoria where modulo='PRODUCTO' and accion='CREAR'", Integer.class) >= 4);
        compruebaCajaVenta(jwt, admin, cajas, ventas, id);
    }

    private void compruebaCajaVenta(String jwt, long usuario, long cajas, long ventas, long producto) throws Exception {
        for (String accion : List.of("ABRIR_PROPIA", "CERRAR_PROPIA", "REGISTRAR_MOVIMIENTO", "CONSULTA_ADMINISTRATIVA")) {
            conceder(jwt, usuario, cajas, accion);
        }
        conceder(jwt, usuario, ventas, "REGISTRAR");
        long cliente = jdbc.queryForObject("""
                insert into clientes (tipo_cliente, primer_nombre, primer_apellido, tipo_documento, documento, email, estado)
                values ('PERSONA_NATURAL', 'Cliente', 'Sintetico', 'CEDULA_CIUDADANIA', '900007', 'caja@example.test', true)
                returning id_cliente
                """, Long.class);
        var efectivo = Map.of("cliente", Map.of("idCliente", cliente), "metodoPago", "EFECTIVO", "montoRecibido", 200,
                "items", List.of(Map.of("producto", Map.of("idProducto", producto), "cantidad", 1)));
        var transferencia = Map.of("cliente", Map.of("idCliente", cliente), "metodoPago", "TRANSFERENCIA",
                "items", List.of(Map.of("producto", Map.of("idProducto", producto), "cantidad", 1)));
        assertEquals("CAJA_REQUERIDA", get("POST", "/ventas", jwt, efectivo, 409).path("code").stringValue());
        for (String monto : List.of("-1", "0", "10.001")) {
            request("POST", "/cajas/abrir", jwt, Map.of("montoInicial", monto), 400);
        }
        var apertura = get("POST", "/cajas/abrir", jwt, Map.of("montoInicial", 100), 200);
        long caja = apertura.path("idCaja").asLong();
        assertEquals(usuario, apertura.path("idUsuario").asLong());
        assertEquals("ABIERTA", apertura.path("estadoCaja").stringValue());
        importe(apertura, "efectivoEsperado", "100");
        request("POST", "/cajas/abrir", jwt, Map.of("montoInicial", 100), 409);

        var ventaEfectivo = get("POST", "/ventas", jwt, efectivo, 200);
        long idVenta = ventaEfectivo.path("idVenta").asLong();
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from ventas where id_venta=? and id_usuario=? and id_caja=? and cambio=81",
                Integer.class, idVenta, usuario, caja));
        request("POST", "/ventas", jwt, transferencia, 200);
        long inactiva = get("POST", "/ventas", jwt, efectivo, 200).path("idVenta").asLong();
        request("PATCH", "/ventas/desactivar/" + inactiva, jwt, null, 403);
        conceder(jwt, usuario, ventas, "ANULAR");
        request("PATCH", "/ventas/desactivar/" + inactiva, jwt, null, 204);
        request("POST", "/movimientos-caja", jwt,
                Map.of("idCaja", caja, "tipo", "ENTRADA", "monto", 50, "motivo", "Entrada sintética"), 200);
        request("POST", "/movimientos-caja", jwt,
                Map.of("idCaja", caja, "tipo", "SALIDA", "monto", 20, "motivo", "Salida sintética"), 200);

        var activa = get("GET", "/cajas/activa", jwt, null, 200);
        importe(activa, "efectivoEsperado", "249");
        importe(activa, "transferenciaEsperada", "119");
        conceder(jwt, usuario, ventas, "CAMBIAR_METODO_PAGO");
        String rutaCambio = "/ventas/" + idVenta + "/metodo-pago?metodoPago=";
        request("PATCH", rutaCambio + "TRANSFERENCIA", jwt, null, 200);
        var corregida = get("GET", "/cajas/activa", jwt, null, 200);
        importe(corregida, "efectivoEsperado", "130");
        importe(corregida, "transferenciaEsperada", "238");
        request("PATCH", rutaCambio + "EFECTIVO", jwt, null, 200);
        assertEquals(2, jdbc.queryForObject(
                "select count(*) from auditoria where accion='CAMBIAR METODO DE PAGO'", Integer.class));
        request("POST", "/cajas/cerrar", jwt, Map.of("efectivoReal", -1, "transferenciaReal", 120), 400);
        assertEquals("OBSERVACION_CIERRE_REQUERIDA", get("POST", "/cajas/cerrar", jwt,
                Map.of("efectivoReal", 247, "transferenciaReal", 120, "observacion", " "), 400).path("code").stringValue());
        assertEquals("ABIERTA", get("GET", "/cajas/activa", jwt, null, 200).path("estadoCaja").stringValue());
        var cierre = get("POST", "/cajas/cerrar", jwt, Map.of("cajaActivaId", caja, "efectivoReal", 247,
                "transferenciaReal", 120, "observacion", "Diferencia de prueba"), 200);
        assertEquals("CIERRE_CON_DIFERENCIA", cierre.path("resultadoCierre").stringValue());
        assertEquals(usuario, cierre.path("idUsuarioCierre").asLong());
        assertEquals("Diferencia de prueba", cierre.path("observacionCierre").stringValue());
        importe(cierre, "efectivoEsperado", "249");
        importe(cierre, "transferenciaEsperada", "119");
        importe(cierre, "diferenciaEfectivo", "-2");
        importe(cierre, "diferenciaTransferencia", "1");
        importe(cierre, "montoFinal", "367");
        assertTrue(cierre.path("conteoRealizado").asBoolean());
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from cajas where id_caja=? and id_cajero=? and estado_caja='CERRADA'
                and monto_inicial=100 and total_ventas=238 and total_efectivo=119 and total_transferencia=119
                and efectivo_real=247 and transferencia_real=120 and diferencia_efectivo=-2
                and diferencia_transferencia=1 and monto_final=367
                """, Integer.class, caja, usuario));
        importe(get("GET", "/cajas/" + caja, jwt, null, 200), "efectivoEsperado", "249");
        assertEquals("CAJA_NO_ABIERTA", get("GET", "/cajas/activa", jwt, null, 404).path("code").stringValue());
        assertEquals("CAJA_REQUERIDA", get("POST", "/ventas", jwt, efectivo, 409).path("code").stringValue());
        var ventaEnCerrada = new HashMap<String, Object>(efectivo);
        ventaEnCerrada.put("cajaActivaId", caja);
        assertEquals("CAJA_CERRADA", get("POST", "/ventas", jwt, ventaEnCerrada, 409).path("code").stringValue());
        assertEquals("CAJA_CERRADA", get("PATCH", "/ventas/desactivar/" + idVenta, jwt, null, 409).path("code").stringValue());
        conceder(jwt, usuario, ventas, "REACTIVAR");
        assertEquals("CAJA_CERRADA", get("PATCH", "/ventas/activar/" + inactiva, jwt, null, 409).path("code").stringValue());
        assertEquals("CAJA_CERRADA", get("PATCH", "/ventas/" + idVenta + "/metodo-pago?metodoPago=TRANSFERENCIA",
                jwt, null, 409).path("code").stringValue());
        assertEquals("CAJA_CERRADA", get("POST", "/movimientos-caja", jwt,
                Map.of("idCaja", caja, "tipo", "SALIDA", "monto", 20, "motivo", "No debe registrarse"), 409).path("code").stringValue());
        assertEquals("CAJA_CERRADA", get("POST", "/cajas/cerrar", jwt,
                Map.of("cajaActivaId", caja, "efectivoReal", 247, "transferenciaReal", 120, "observacion", "No modificar"), 409)
                .path("code").stringValue());
        assertEquals(3, jdbc.queryForObject("select count(*) from ventas", Integer.class));

        var urlCierre = "/cajas/" + caja + "/cierre";
        var urlAjuste = "/cajas/" + caja + "/ajustes";
        var urlReporte = "/cajas/" + caja + "/reporte-cierre";
        var ajuste = Map.of("ventaId", idVenta, "metodoPago", "EFECTIVO", "importeAjustado", 110,
                "motivo", "Devolución de prueba", "impactoEfectivoFisico", true);
        request("GET", urlCierre, jwt, null, 403);
        request("GET", urlReporte, jwt, null, 403);
        request("POST", urlAjuste, jwt, ajuste, 403);
        conceder(jwt, usuario, cajas, "CONSULTA_CIERRE");
        conceder(jwt, usuario, cajas, "REPORTE_CIERRE");
        var foto = get("GET", urlCierre, jwt, null, 200);
        conceder(jwt, usuario, ventas, "AJUSTAR_CERRADA");
        var ajustada = get("POST", urlAjuste, jwt, ajuste, 201);
        importe(ajustada, "importeAnterior", "119");
        importe(ajustada, "importeAjustado", "110");
        assertEquals(usuario, ajustada.path("idUsuario").asLong());
        assertTrue(ajustada.path("impactoEfectivoFisico").asBoolean());
        var reporte = get("GET", urlReporte, jwt, null, 200);
        assertEquals(foto, reporte.path("cierre"));
        assertEquals(1, reporte.path("totalElements").asInt());
        assertEquals(ajustada, reporte.path("ajustes").get(0));
        assertEquals(foto, get("GET", urlCierre, jwt, null, 200));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update cierres_caja set efectivo_esperado=0 where id_caja=?", caja));
        assertEquals(foto, get("GET", urlCierre, jwt, null, 200));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ventas where id_venta=? and estado=true and metodo_pago='EFECTIVO' and total=119
                """, Integer.class, idVenta));
        assertEquals(1, jdbc.queryForObject("select count(*) from auditoria where accion='AJUSTAR_CERRADA'", Integer.class));

        long forzada = get("POST", "/cajas/abrir", jwt, Map.of("montoInicial", 100), 200).path("idCaja").asLong();
        assertEquals("CAJA_CERRADA", get("POST", "/ventas", jwt, ventaEnCerrada, 409).path("code").stringValue());
        request("POST", "/ventas", jwt, transferencia, 200);
        request("POST", "/movimientos-caja", jwt,
                Map.of("idCaja", forzada, "tipo", "SALIDA", "monto", 20, "motivo", "Salida sintética"), 200);
        request("POST", "/cajas/cerrar/admin/" + forzada, jwt, null, 403);
        conceder(jwt, usuario, cajas, "CIERRE_FORZADO");
        request("POST", "/cajas/cerrar/admin/" + forzada, jwt, null, 200);
        var sinConteo = get("GET", "/cajas/" + forzada, jwt, null, 200);
        assertEquals("CERRADA", sinConteo.path("estadoCaja").stringValue());
        assertEquals("CIERRE_SIN_CONTEO", sinConteo.path("resultadoCierre").stringValue());
        assertFalse(sinConteo.path("conteoRealizado").asBoolean());
        assertTrue(sinConteo.path("montoFinal").isNull());
        importe(sinConteo, "efectivoEsperado", "80");
        importe(sinConteo, "transferenciaEsperada", "119");
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from cajas where id_caja=? and estado_caja='CERRADA'
                and total_ventas=119 and total_efectivo=0 and total_transferencia=119
                and efectivo_real is null and transferencia_real is null
                and diferencia_efectivo is null and diferencia_transferencia is null
                """, Integer.class, forzada));

        for (int contado : new int[]{100, 107}) {
            long nueva = get("POST", "/cajas/abrir", jwt, Map.of("montoInicial", 100), 200).path("idCaja").asLong();
            var resultado = get("POST", "/cajas/cerrar", jwt,
                    Map.of("cajaActivaId", nueva, "efectivoReal", contado, "transferenciaReal", 0,
                            "observacion", contado == 100 ? "" : "Sobrante de prueba"), 200);
            assertEquals(contado == 100 ? "CIERRE_OK" : "CIERRE_CON_DIFERENCIA", resultado.path("resultadoCierre").stringValue());
            importe(resultado, "diferenciaEfectivo", Integer.toString(contado - 100));
        }
        compruebaConcurrencia(jwt, efectivo);
    }

    private void compruebaConcurrencia(String jwt, Map<String, ?> efectivo) throws Exception {
        long caja = get("POST", "/cajas/abrir", jwt, Map.of("montoInicial", 100), 200).path("idCaja").asLong();
        var venta = new HashMap<String, Object>(efectivo);
        venta.put("cajaActivaId", caja);
        var inicio = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var ventaFutura = executor.submit(() -> {
                inicio.await(10, TimeUnit.SECONDS);
                return request("POST", "/ventas", jwt, venta, -1);
            });
            var cierreFuturo = executor.submit(() -> {
                inicio.await(10, TimeUnit.SECONDS);
                return get("POST", "/cajas/cerrar", jwt, Map.of("cajaActivaId", caja, "efectivoReal", 100,
                        "transferenciaReal", 0, "observacion", "Prueba concurrente"), 200);
            });
            var ventaRespuesta = ventaFutura.get(20, TimeUnit.SECONDS);
            var cierre = cierreFuturo.get(20, TimeUnit.SECONDS);
            int ventasGuardadas = jdbc.queryForObject("select count(*) from ventas where id_caja=?", Integer.class, caja);
            if (ventaRespuesta.statusCode() == 200) {
                assertEquals(1, ventasGuardadas);
                importe(cierre, "efectivoEsperado", "219");
            } else {
                assertEquals(409, ventaRespuesta.statusCode());
                assertEquals("CAJA_CERRADA", JSON.readTree(ventaRespuesta.body()).path("code").stringValue());
                assertEquals(0, ventasGuardadas);
                importe(cierre, "efectivoEsperado", "100");
            }
        }
    }

    private void conceder(String jwt, long usuario, long modulo, String accion) throws Exception {
        request("PATCH", "/reglas/permisos", jwt,
                Map.of("usuarioId", usuario, "moduloId", modulo, "accion", accion, "valor", true), 204);
    }

    private static void importe(JsonNode respuesta, String campo, String esperado) {
        assertTrue(respuesta.path(campo).isNumber(), campo);
        assertEquals(0, new BigDecimal(esperado).compareTo(respuesta.path(campo).decimalValue()), campo);
    }

    private long modulo(String codigo) {
        return jdbc.queryForObject("insert into modulos (codigo_modulo,archivo,nombre_modulo,zona) values (?, 'test', ?, 'test') returning id_modulo",
                Long.class, codigo, codigo);
    }

    private long cuenta(String nombre, String documento) {
        return jdbc.queryForObject("""
                insert into usuarios (username,password,primer_nombre,primer_apellido,tipo_documento,documento,estado)
                values (?,?,'Prueba','Catalogo','CEDULA_CIUDADANIA',?,true) returning id_usuario
                """, Long.class, nombre, passwords.encode(LOGIN_PASSWORD), documento);
    }

    private void reglas(long usuario, long modulo, boolean consulta, boolean inserta, boolean edita, boolean reporte) {
        jdbc.update("""
                insert into reglas (usuario_id,modulo_id,regla_consulta,regla_insercion,regla_actualizacion,regla_reporte)
                values (?,?,?,?,?,?)
                """, usuario, modulo, consulta, inserta, edita, reporte);
    }

    private String login(String usuario) throws Exception {
        var identidad = get("POST", "/auth/login", null, Map.of("username", usuario, "password", LOGIN_PASSWORD), 200);
        var token = identidad.path("token").stringValue("");
        assertFalse(token.isBlank(), "Login debe devolver un JWT");
        return token;
    }

    private Map<String, Object> producto(String nombre, long categoria, String interno, String barras, String tratamiento) {
        return new HashMap<>(Map.of("nombre", nombre, "categoriaId", categoria, "codigoInterno", interno,
                "codigoBarras", barras, "costo", "80.12", "precioventa", "119.00", "tratamientoIvaCodigo", tratamiento));
    }

    private long assertProducto(Map<String, Object> body, String jwt, String base, int stock) throws Exception {
        var r = get("POST", "/productos", jwt, body, 200);
        assertEquals(0, new java.math.BigDecimal(base).compareTo(r.path("precioSinIva").decimalValue()));
        assertEquals(0, new java.math.BigDecimal("80.12").compareTo(r.path("costo").decimalValue()));
        assertEquals(0, new java.math.BigDecimal("119").compareTo(r.path("precioventa").decimalValue()));
        assertEquals(body.get("tratamientoIvaCodigo"), r.path("tratamientoIva").path("codigo").stringValue());
        assertEquals(stock, r.path("stockActual").asInt());
        assertTrue(r.path("estado").asBoolean());
        return r.path("idProducto").asLong();
    }

    private JsonNode get(String metodo, String recurso, String jwt, Object body, int status) throws Exception {
        return JSON.readTree(request(metodo, recurso, jwt, body, status).body());
    }

    private HttpResponse<byte[]> request(String metodo, String recurso, String jwt, Object body, int status) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + recurso))
                .timeout(java.time.Duration.ofSeconds(15));
        if (jwt != null) req.header("Authorization", "Bearer " + jwt);
        if (body != null) req.header("Content-Type", "application/json");
        req.method(metodo, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        var response = client.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
        if (status >= 0) assertEquals(status, response.statusCode(), metodo + " " + recurso);
        return response;
    }
}
