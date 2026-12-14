package com.sistemaposjcs.sistemaposjcs.modules.ventas;

import com.sistemaposjcs.sistemaposjcs.modules.ventas.dto.RegistrarVentaRequest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.TipoComprador;
import static org.junit.jupiter.api.Assertions.*;

class RegistrarVentaRequestTest {
    @Test
    void registrarNoPuedeEditarUnaVentaExistenteNiElegirOperadorCajaOEstado() {
        var request = new JsonMapper().readValue("""
                {"idVenta":900,"estado":false,"usuario":{"idUsuario":12},
                 "caja":{"idCaja":55},"total":10,"cliente":{"idCliente":1},
                 "metodoPago":"TRANSFERENCIA",
                 "items":[{"producto":{"idProducto":4},"cantidad":2,"idItem":91,"precioUnitario":1}]}
                """, RegistrarVentaRequest.class);
        var venta = request.nuevaVenta();
        assertNull(venta.getIdVenta());
        assertNull(venta.getCaja());
        assertNull(venta.getUsuario());
        assertTrue(venta.getEstado());
        assertEquals(0, venta.getTotal().signum());
        assertNull(venta.getItems().getFirst().getPrecioUnitario());
        assertEquals(4L, venta.getItems().getFirst().getProducto().getIdProducto());
    }

    @Test
    void permiteConsumidorFinalSinCrearClienteArtificial() {
        var request = new JsonMapper().readValue("""
                {"tipoComprador":"CONSUMIDOR_FINAL","metodoPago":"TRANSFERENCIA",
                 "items":[{"producto":{"idProducto":4},"cantidad":1}]}
                """, RegistrarVentaRequest.class);
        var venta = request.nuevaVenta();
        assertNull(venta.getCliente());
        assertEquals(TipoComprador.CONSUMIDOR_FINAL, venta.getTipoComprador());
    }
}
