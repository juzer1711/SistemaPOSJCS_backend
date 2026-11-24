package com.sistemaposjcs.sistemaposjcs.modules.productos.service;

import com.sistemaposjcs.sistemaposjcs.modules.categorias.model.Categoria;
import com.sistemaposjcs.sistemaposjcs.modules.categorias.repository.CategoriaRepository;
import com.sistemaposjcs.sistemaposjcs.modules.productos.dto.*;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.*;
import com.sistemaposjcs.sistemaposjcs.modules.productos.repository.*;
import com.sistemaposjcs.sistemaposjcs.modules.autenticacion.service.UsuarioAuthService;
import com.sistemaposjcs.sistemaposjcs.service.AuditoriaService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class ProductoServiceTest {
    @Mock ProductoRepository productos;
    @Mock CategoriaRepository categorias;
    @Mock TratamientoIvaRepository tratamientos;
    @Mock AuditoriaService auditoria;
    @Mock UsuarioAuthService identidad;
    @InjectMocks ProductoService service;

    @ParameterizedTest
    @CsvSource({"GRAVADO_19,19,11900,10000.00", "GRAVADO_5,5,10500,10000.00",
            "EXENTO_0,0,11900,11900.00", "EXCLUIDO,0,11900,11900.00"})
    void calculaBaseYConservaTratamientosDistintos(String codigo, String porcentaje, String precio, String base) {
        prepararGuardado();
        catalogo(codigo, porcentaje);
        ProductoRequest request = request(); request.setTratamientoIvaCodigo(codigo);
        request.setPrecioventa(new BigDecimal(precio));
        ProductoResponse response = service.createProducto(request);
        assertEquals(new BigDecimal(base), response.precioSinIva());
        assertEquals(codigo, response.tratamientoIva().codigo());
        assertEquals(0, response.stockActual()); assertEquals(true, response.estado());
    }

    @Test
    void altaLegacyConIva19SeResuelveContraCatalogo() {
        prepararGuardado(); catalogo("GRAVADO_19", "19");
        ProductoRequest request = request(); request.setTratamientoIvaCodigo(null); request.setIva(IVA.IVA_19);
        assertEquals("GRAVADO_19", service.createProducto(request).tratamientoIva().codigo());
    }

    @Test
    void ivaCeroNoSeClasificaAutomaticamenteAlCrear() {
        when(categorias.findById(1L)).thenReturn(Optional.of(categoria()));
        ProductoRequest request = request(); request.setTratamientoIvaCodigo(null); request.setIva(IVA.IVA_0);
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.createProducto(request)).getStatusCode());
        verify(productos, never()).saveAndFlush(any());
    }

    @Test
    void entradaContradictoriaEntreTratamientoYEnumSeRechaza() {
        when(categorias.findById(1L)).thenReturn(Optional.of(categoria())); catalogo("GRAVADO_19", "19");
        ProductoRequest request = request(); request.setIva(IVA.IVA_5);
        assertThrows(ResponseStatusException.class, () -> service.createProducto(request));
        verify(productos, never()).saveAndFlush(any());
    }

    @Test
    void tratamientoInactivoNoPuedeAsignarse() {
        when(categorias.findById(1L)).thenReturn(Optional.of(categoria()));
        TratamientoIva tratamiento = mock(TratamientoIva.class);
        when(tratamientos.findById("GRAVADO_19")).thenReturn(Optional.of(tratamiento));
        assertThrows(ResponseStatusException.class, () -> service.createProducto(request()));
        verify(productos, never()).saveAndFlush(any());
    }

    @Test
    void rechazaCategoriaInexistenteCon400() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.createProducto(request())).getStatusCode());
        verify(productos, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @CsvSource({"interno", "barras"})
    void duplicadoEnCualquieraDeLosCodigosDevuelve409(String campo) {
        Producto existente = producto(); existente.setIdProducto(9L);
        ProductoRequest request = request();
        if (campo.equals("interno")) when(productos.findByCodigoInterno("SKU-01")).thenReturn(Optional.of(existente));
        else {
            request.setCodigoBarras("00123456");
            when(productos.findByCodigoBarras("00123456")).thenReturn(Optional.of(existente));
        }
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.createProducto(request)).getStatusCode());
        verify(productos, never()).saveAndFlush(any());
    }

    @Test
    void edicionPreservaInventarioEstadoYMinimoYPermiteMantenerSuPropioCodigo() {
        prepararGuardado(); catalogo("GRAVADO_19", "19");
        Producto p = producto(); p.setStockActual(23); p.setStockMinimo(8); p.setEstado(false);
        when(productos.findByIdForUpdate(1L)).thenReturn(Optional.of(p));
        when(productos.findByCodigoInterno("SKU-01")).thenReturn(Optional.of(p));
        ProductoRequest request = request(); request.setStockMinimo(99);
        ProductoResponse response = service.updateProducto(1L, request);
        assertEquals(23, response.stockActual()); assertEquals(8, response.stockMinimo());
        assertEquals(false, response.estado());
        verify(productos).findByIdForUpdate(1L);
    }

    @Test
    void edicionLegacyDeIvaCeroMantienePendienteSinInventarExencion() {
        prepararGuardado(); Producto p = producto(); p.setIva(IVA.IVA_0);
        when(productos.findByIdForUpdate(1L)).thenReturn(Optional.of(p));
        ProductoRequest request = request(); request.setTratamientoIvaCodigo(null); request.setIva(IVA.IVA_0);
        assertNull(service.updateProducto(1L, request).tratamientoIva());
        verifyNoInteractions(tratamientos);
    }

    @Test
    void formularioLegacyNoBorraCodigoInternoNiTratamientoExcluido() {
        prepararGuardado(); TratamientoIva tratamiento = catalogo("EXCLUIDO", "0");
        Producto p = producto(); p.setTratamientoIva(tratamiento); p.setIva(IVA.IVA_0);
        when(productos.findByIdForUpdate(1L)).thenReturn(Optional.of(p));
        ProductoRequest request = request(); request.setCodigoInterno(null); request.setCodigoBarras("00123456");
        request.setTratamientoIvaCodigo(null); request.setIva(IVA.IVA_0);
        assertEquals("SKU-01", service.updateProducto(1L, request).codigoInterno());
        verify(tratamientos, never()).findById(any());
    }

    @Test
    void falloDeAuditoriaNoSeOcultaAlGuardar() {
        prepararGuardado(); catalogo("GRAVADO_19", "19");
        doThrow(new IllegalStateException("Fallo simulado")).when(auditoria).registrar(any(), any(), any(), any());
        assertThrows(IllegalStateException.class, () -> service.createProducto(request()));
    }

    @Test
    void minimoNoAceptaNulosNiNegativos() {
        assertThrows(ResponseStatusException.class, () -> service.actualizarStockMinimo(1L, null));
        assertThrows(ResponseStatusException.class, () -> service.actualizarStockMinimo(1L, -1));
        verifyNoInteractions(productos);
    }

    @Test
    void inexistenteDevuelve404() {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.getProductoById(1L)).getStatusCode());
    }

    @Test
    void paginacionTieneLimiteDesempateYOrdenPermitido() {
        Pageable normalizado = service.limitarPageable(PageRequest.of(3, 500, Sort.by("precioVentaConIva")));
        assertEquals(100, normalizado.getPageSize()); assertEquals(3, normalizado.getPageNumber());
        assertNotNull(normalizado.getSort().getOrderFor("precioventa"));
        assertNotNull(normalizado.getSort().getOrderFor("idProducto"));
        assertThrows(ResponseStatusException.class,
                () -> service.limitarPageable(PageRequest.of(0, 10, Sort.by("categoria.password"))));
        assertThrows(ResponseStatusException.class, () -> service.buildSpec("x".repeat(151), null, true));
        assertThrows(ResponseStatusException.class, () -> service.buildSpec(null, -1L, true));
    }

    private void prepararGuardado() {
        when(categorias.findById(1L)).thenReturn(Optional.of(categoria()));
        when(productos.saveAndFlush(any())).thenAnswer(i -> { Producto p = i.getArgument(0); p.setIdProducto(1L); return p; });
    }

    private TratamientoIva catalogo(String codigo, String porcentaje) {
        TratamientoIva t = mock(TratamientoIva.class);
        lenient().when(t.getCodigo()).thenReturn(codigo);
        lenient().when(t.getDescripcion()).thenReturn(codigo);
        lenient().when(t.getNaturaleza()).thenReturn(codigo.startsWith("GRAVADO") ? TratamientoIva.Naturaleza.GRAVADO
                : codigo.equals("EXCLUIDO") ? TratamientoIva.Naturaleza.EXCLUIDO : TratamientoIva.Naturaleza.EXENTO);
        lenient().when(t.getPorcentaje()).thenReturn(codigo.equals("EXCLUIDO") ? null : new BigDecimal(porcentaje));
        lenient().when(t.fraccion()).thenCallRealMethod();
        lenient().when(t.isActivo()).thenReturn(true);
        lenient().when(tratamientos.findById(codigo)).thenReturn(Optional.of(t));
        return t;
    }

    private Categoria categoria() { Categoria c = new Categoria(); c.setId(1L); c.setNombre("Papeleria"); return c; }

    private Producto producto() {
        Producto p = new Producto(); p.setIdProducto(1L); p.setNombre("Cuaderno"); p.setCategoria(categoria());
        p.setCodigoInterno("SKU-01"); p.setDescripcion(""); p.setCosto(new BigDecimal("5000.00"));
        p.setPrecioventa(new BigDecimal("11900.00")); p.setPrecioSinIva(new BigDecimal("10000.00"));
        p.setIva(IVA.IVA_19); p.setEstado(true); p.setStockActual(0); p.setStockMinimo(0); return p;
    }

    private ProductoRequest request() {
        ProductoRequest r = new ProductoRequest(); r.setNombre("Cuaderno"); r.setCategoriaId(1L);
        r.setCodigoInterno("SKU-01"); r.setCosto(new BigDecimal("5000.00"));
        r.setPrecioventa(new BigDecimal("11900.00")); r.setTratamientoIvaCodigo("GRAVADO_19"); return r;
    }
}
