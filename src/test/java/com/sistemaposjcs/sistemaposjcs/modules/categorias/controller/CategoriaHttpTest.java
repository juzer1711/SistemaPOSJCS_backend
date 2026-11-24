package com.sistemaposjcs.sistemaposjcs.modules.categorias.controller;

import com.sistemaposjcs.sistemaposjcs.exception.GlobalExceptionHandler;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.dto.CategoriaResponse;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.service.CategoriaService;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.interceptor.AutorizacionInterceptor;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.service.AutorizacionService;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoAccion;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** MVC e interceptor reales; servicio, identidad y permisos simulados. */
class CategoriaHttpTest {
    private final CategoriaService categorias = mock(CategoriaService.class);
    private final AutorizacionService permisos = mock(AutorizacionService.class);
    private MockMvc mvc;
    @BeforeEach void preparar() {
        mvc = MockMvcBuilders.standaloneSetup(new CategoriaController(categorias))
                .setCustomArgumentResolvers(new org.springframework.data.web.PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addInterceptors(new AutorizacionInterceptor(permisos)).build();
    }
    @AfterEach void limpiar() { SecurityContextHolder.clearContext(); }

    @Test void requiereSesion() throws Exception {
        mvc.perform(get("/api/categorias")).andExpect(status().isUnauthorized());
        verifyNoInteractions(categorias);
    }

    @Test void consultaConservaIdDelListadoLegacyYDeLasEscrituras() throws Exception {
        conceder(PermisoAccion.CONSULTA);
        when(categorias.getCategorias()).thenReturn(List.of(new CategoriaResponse(1L, "Papeleria")));
        mvc.perform(get("/api/categorias")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idCategoria").value(1)).andExpect(jsonPath("$[0].id").value(1));
    }

    @Test void creacionNoExigeConsultaYNoAceptaIdComoCampoEditable() throws Exception {
        conceder(PermisoAccion.INSERCION);
        when(categorias.createCategoria(any())).thenReturn(new CategoriaResponse(2L, "Ferreteria"));
        mvc.perform(post("/api/categorias").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Ferreteria\",\"id\":999}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(2));
        verify(permisos, never()).tienePermiso(any(), any(), eq(PermisoAccion.CONSULTA));
    }

    @Test void actualizarUsaActualizacionIndependienteDeConsulta() throws Exception {
        conceder(PermisoAccion.ACTUALIZACION);
        mvc.perform(put("/api/categorias/1").contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Nueva\"}"))
                .andExpect(status().isOk());
        verify(categorias).updateCategoria(eq(1L), any());
        verify(permisos, never()).tienePermiso(any(), any(), eq(PermisoAccion.CONSULTA));
    }

    @Test void consultaNoPermiteCrearNiActualizar() throws Exception {
        conceder(PermisoAccion.CONSULTA);
        mvc.perform(post("/api/categorias").contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Nueva\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/categorias/1").contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Nueva\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(categorias);
    }

    @ParameterizedTest @ValueSource(strings = {"{}", "{\"nombre\":null}", "{\"nombre\":\"   \"}"})
    void nombreObligatorioConErrorDeCampo(String json) throws Exception {
        conceder(PermisoAccion.INSERCION);
        mvc.perform(post("/api/categorias").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.nombre").exists());
        verifyNoInteractions(categorias);
    }

    @Test void longitudMaximaSeValidaEnServidor() throws Exception {
        conceder(PermisoAccion.INSERCION);
        mvc.perform(post("/api/categorias").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"" + "x".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(categorias);
    }

    private void conceder(PermisoAccion accion) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("operador", null, List.of()));
        when(permisos.tienePermiso("operador", "PRODUCTOS", accion)).thenReturn(true);
    }
}
