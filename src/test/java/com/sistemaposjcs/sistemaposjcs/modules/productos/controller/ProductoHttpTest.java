package com.sistemaposjcs.sistemaposjcs.modules.productos.controller;

import com.sistemaposjcs.sistemaposjcs.exception.GlobalExceptionHandler;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.interceptor.AutorizacionInterceptor;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoAccion;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.service.AutorizacionService;
import com.sistemaposjcs.sistemaposjcs.modules.productos.dto.*;
import com.sistemaposjcs.sistemaposjcs.modules.productos.service.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.*;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** MVC/interceptor reales; servicio, identidad y concesiones simulados. */
class ProductoHttpTest {
    private final ProductoService productos = mock(ProductoService.class);
    private final ProductoExportService exportacion = mock(ProductoExportService.class);
    private final AutorizacionService permisos = mock(AutorizacionService.class);
    private MockMvc mvc;
    private static final String DATOS = """
            {"nombre":"Cuaderno","categoriaId":1,"codigoInterno":"SKU-01",
            "costo":5000,"precioVentaConIva":11900,"tratamientoIvaCodigo":"GRAVADO_19"}
            """;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.standaloneSetup(new ProductoController(productos),
                new ProductoVentaController(productos), new ProductoExportController(exportacion))
                .setCustomArgumentResolvers(new org.springframework.data.web.PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addInterceptors(new AutorizacionInterceptor(permisos)).build();
    }
    @AfterEach void limpiar() { SecurityContextHolder.clearContext(); }

    @Test void sinSesionDeniegaConsultaYEscritura() throws Exception {
        mvc.perform(get("/api/productos")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON).content(DATOS))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(productos);
    }

    @Test void consultaNoConcedeCrearEditarNiExportar() throws Exception {
        autenticar();
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON).content(DATOS))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/productos/1").contentType(MediaType.APPLICATION_JSON).content(DATOS))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/export/productos/csv")).andExpect(status().isForbidden());
        verifyNoInteractions(productos, exportacion);
    }

    @Test void altaAceptaCodigoInternoYAliasDePrecioSinExigirConsulta() throws Exception {
        conceder("PRODUCTOS", PermisoAccion.INSERCION);
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON).content(DATOS))
                .andExpect(status().isOk());
        verify(productos).createProducto(argThat(r -> r.getCategoriaId() == 1L
                && r.getCodigoBarras() == null && r.getPrecioventa().intValueExact() == 11900));
        verify(permisos, never()).tienePermiso(any(), any(), eq(PermisoAccion.CONSULTA));
    }

    @Test void aceptaImportesExactosComoTextoDesdeElFormulario() throws Exception {
        conceder("PRODUCTOS", PermisoAccion.INSERCION);
        String datos = DATOS.replace("5000", "\"99999999999999999.99\"")
                .replace("\"categoriaId\":1", "\"categoriaId\":\"1\"");
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON).content(datos))
                .andExpect(status().isOk());
        verify(productos).createProducto(argThat(r -> r.getCategoriaId() == 1L
                && r.getCosto().toPlainString().equals("99999999999999999.99")));
    }

    @Test void contratoLegacyDeCategoriaYPrecioSigueAceptandose() throws Exception {
        conceder("PRODUCTOS", PermisoAccion.INSERCION);
        String datos = DATOS.replace("\"categoriaId\":1", "\"categoria\":{\"id\":1}")
                .replace("precioVentaConIva", "precioventa")
                .replace("\"tratamientoIvaCodigo\":\"GRAVADO_19\"", "\"iva\":\"IVA_19\"");
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON).content(datos))
                .andExpect(status().isOk());
        verify(productos).createProducto(argThat(r -> r.getCategoria().id() == 1L && r.getIva() != null));
    }

    @Test void codigosVaciosProducenErrorDeFormulario() throws Exception {
        conceder("PRODUCTOS", PermisoAccion.INSERCION);
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                .content(DATOS.replace("SKU-01", "  "))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.identificacionValida").exists());
        verifyNoInteractions(productos);
    }

    @ParameterizedTest @ValueSource(strings = {"0", "-1", "null", "1.001"})
    void importesInvalidosSeRechazanAntesDelServicio(String costo) throws Exception {
        conceder("PRODUCTOS", PermisoAccion.INSERCION);
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                .content(DATOS.replace("5000", costo))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.costo").exists());
        verifyNoInteractions(productos);
    }

    @Test void desactivarConDeleteLegacyExigeActualizacion() throws Exception {
        conceder("PRODUCTOS", PermisoAccion.ACTUALIZACION);
        mvc.perform(delete("/api/productos/desactivar/1")).andExpect(status().isNoContent());
        verify(productos).desactivarProducto(1L);
        verify(permisos, never()).tienePermiso(any(), any(), eq(PermisoAccion.DELETE));
    }

    @Test void reporteEsIndependienteDeConsulta() throws Exception {
        conceder("PRODUCTOS", PermisoAccion.REPORTE);
        when(exportacion.csv(null, null, null)).thenReturn(new byte[0]);
        mvc.perform(get("/api/export/productos/csv")).andExpect(status().isOk());
        verify(permisos, never()).tienePermiso(any(), any(), eq(PermisoAccion.CONSULTA));
    }

    @Test void opcionesParaCrearNoExigenPermisoDeConsulta() throws Exception {
        conceder("PRODUCTOS", PermisoAccion.INSERCION);
        when(productos.listarCategorias()).thenReturn(List.of());
        when(productos.listarTratamientos()).thenReturn(List.of());
        mvc.perform(get("/api/productos/opciones/crear")).andExpect(status().isOk());
        verify(permisos, never()).tienePermiso(any(), any(), eq(PermisoAccion.CONSULTA));
    }

    @Test void selectorDeVentaUsaInsercionVentasYNoExponeCosto() throws Exception {
        conceder("VENTAS", PermisoAccion.INSERCION);
        when(productos.buscarParaVenta(any(), any(), any())).thenReturn(new PageImpl<>(List.of(
                new ProductoVentaResponse(1L, "Cuaderno", "SKU-01", null,
                        java.math.BigDecimal.TEN, java.math.BigDecimal.TEN, 5, 3, "UNIDAD", null,
                        new java.math.BigDecimal("0.19"))), PageRequest.of(0, 20), 1));
        mvc.perform(get("/api/productos/para-venta")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].costo").doesNotExist())
                .andExpect(jsonPath("$.content[0].codigoInterno").value("SKU-01"))
                .andExpect(jsonPath("$.content[0].stockMinimo").value(3))
                .andExpect(jsonPath("$.content[0].ivaPorcentaje").value(0.19));
        verify(permisos, never()).tienePermiso(any(), eq("PRODUCTOS"), any());
    }

    private void conceder(String modulo, PermisoAccion accion) {
        autenticar(); when(permisos.tienePermiso("operador", modulo, accion)).thenReturn(true);
    }
    private void autenticar() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("operador", null, List.of()));
    }
}
