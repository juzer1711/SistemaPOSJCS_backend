package com.sistemaposjcs.sistemaposjcs.modules.categorias.service;

import com.sistemaposjcs.sistemaposjcs.modules.categorias.dto.CategoriaRequest;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.model.Categoria;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.repository.CategoriaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;
import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class CategoriaServiceTest {
    @Mock CategoriaRepository categorias;
    @Mock AuditoriaService auditoria;
    @Mock UsuarioAuthService identidad;
    @InjectMocks CategoriaService service;

    @Test void crearNormalizaNombreYPersisteSoloDatosEditables() {
        when(categorias.saveAndFlush(any())).thenAnswer(i -> { Categoria c = i.getArgument(0); c.setId(1L); return c; });
        var response = service.createCategoria(new CategoriaRequest("  Papeleria  "));
        assertEquals("Papeleria", response.nombre()); assertEquals(1L, response.id());
        verify(categorias).findByNombreNormalizado("Papeleria");
        verify(auditoria).registrar(any(), eq("CATEGORIA"), eq("CREAR"), any());
    }

    @Test void duplicadoNormalizadoDevuelve409SinGuardar() {
        when(categorias.findByNombreNormalizado("PAPELERIA")).thenReturn(Optional.of(categoria()));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.createCategoria(new CategoriaRequest("PAPELERIA"))).getStatusCode());
        verify(categorias, never()).saveAndFlush(any());
    }

    @Test void renombrarBloqueaLaFilaYConservaSuIdParaLasAsociaciones() {
        Categoria c = categoria();
        when(categorias.findByIdForUpdate(1L)).thenReturn(Optional.of(c));
        var response = service.updateCategoria(1L, new CategoriaRequest("Ferreteria"));
        assertEquals(1L, response.id()); assertEquals("Ferreteria", response.nombre());
        verify(categorias).findByIdForUpdate(1L);
        verify(auditoria).registrar(any(), eq("CATEGORIA"), eq("ACTUALIZAR"), any());
    }

    @Test void editarConSuPropioNombreNoEsDuplicadoNiAuditaUnCambioInexistente() {
        Categoria c = categoria();
        when(categorias.findByIdForUpdate(1L)).thenReturn(Optional.of(c));
        when(categorias.findByNombreNormalizado("Papeleria")).thenReturn(Optional.of(c));
        assertEquals("Papeleria", service.updateCategoria(1L, new CategoriaRequest(" Papeleria ")).nombre());
        verify(categorias, never()).saveAndFlush(any()); verifyNoInteractions(auditoria, identidad);
    }

    @Test void consultaYActualizacionInexistentesDevuelven404() {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.getCategoriaById(9L)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.updateCategoria(9L, new CategoriaRequest("Otra"))).getStatusCode());
    }

    @Test void listaParaSelectorTieneOrdenEstable() {
        when(categorias.findAll(Sort.by("nombre", "id"))).thenReturn(List.of(categoria()));
        assertEquals(1L, service.getCategorias().getFirst().idCategoria());
    }

    @Test void busquedaControlaTamanoOrdenYDesempate() {
        when(categorias.findAll(ArgumentMatchers.<Specification<Categoria>>any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        service.buscar("papel", PageRequest.of(2, 500, Sort.by("nombre")));
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(categorias).findAll(ArgumentMatchers.<Specification<Categoria>>any(), page.capture());
        assertEquals(100, page.getValue().getPageSize()); assertEquals(2, page.getValue().getPageNumber());
        assertNotNull(page.getValue().getSort().getOrderFor("id"));
        assertThrows(ResponseStatusException.class, () -> service.buscar(null, PageRequest.of(0, 10, Sort.by("productos"))));
        assertThrows(ResponseStatusException.class, () -> service.buscar("x".repeat(151), PageRequest.of(0, 10)));
    }

    @Test void falloDeAuditoriaNoSeOculta() {
        when(categorias.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        doThrow(new IllegalStateException("Fallo simulado")).when(auditoria).registrar(any(), any(), any(), any());
        assertThrows(IllegalStateException.class, () -> service.createCategoria(new CategoriaRequest("Nueva")));
    }

    private Categoria categoria() { Categoria c = new Categoria(); c.setId(1L); c.setNombre("Papeleria"); return c; }
}
