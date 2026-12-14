package com.sistemaposjcs.sistemaposjcs.modules.ventas.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.sistemaposjcs.sistemaposjcs.model.Cliente;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.ItemFactura;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.Venta;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.MetodoPago;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.Producto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import com.sistemaposjcs.sistemaposjcs.modules.ventas.model.TipoComprador;

/** Conserva la forma que envía el POS. Solo el servidor decide ID, estado, cajero y caja. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RegistrarVentaRequest(
        @Valid ClienteReferencia cliente,
        TipoComprador tipoComprador,
        @NotNull MetodoPago metodoPago,
        @PositiveOrZero BigDecimal montoRecibido,
        @Size(max = 500) String observaciones,
        @Positive Long cajaActivaId,
        @NotEmpty List<@Valid @NotNull Item> items) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ClienteReferencia(@NotNull @Positive Long idCliente) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProductoReferencia(@NotNull @Positive Long idProducto) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(@Valid @NotNull ProductoReferencia producto, @NotNull @Positive Integer cantidad) {}

    public Venta nuevaVenta() {
        Venta venta = new Venta();
        if (cliente != null) {
            Cliente referencia = new Cliente();
            referencia.setIdCliente(cliente.idCliente());
            venta.setCliente(referencia);
        }
        venta.setTipoComprador(tipoComprador == null
                ? (cliente == null ? TipoComprador.CONSUMIDOR_FINAL : TipoComprador.CLIENTE_REGISTRADO)
                : tipoComprador);
        venta.setMetodoPago(metodoPago);
        venta.setMontoRecibido(montoRecibido);
        venta.setObservaciones(observaciones);
        var detalle = new ArrayList<ItemFactura>(items.size());
        for (Item entrada : items) {
            Producto producto = new Producto();
            producto.setIdProducto(entrada.producto().idProducto());
            ItemFactura item = new ItemFactura();
            item.setProducto(producto);
            item.setCantidad(entrada.cantidad());
            detalle.add(item);
        }
        venta.setItems(detalle);
        return venta;
    }
}
