package com.sistemaposjcs.sistemaposjcs.modules.productos.service;

import com.sistemaposjcs.sistemaposjcs.modules.productos.dto.ProductoResponse;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
public class ProductoExportService {
    private static final String[] HEADERS = {"ID", "Nombre", "Categoria", "CodigoBarras", "Descripcion",
            "Costo", "PrecioVenta", "PrecioSinIVA", "IVA", "StockActual", "StockMinimo", "Estado",
            "CodigoInterno", "UnidadMedida", "TratamientoIVA"};
    private final ProductoService productos;
    public ProductoExportService(ProductoService productos) { this.productos = productos; }

    public byte[] excel(String search, Long categoria, Boolean estado) throws IOException {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Productos");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
                sheet.setColumnWidth(i, 24 * 256);
            }
            int[] index = {1};
            productos.recorrerProductos(search, categoria, estado, producto -> {
                if (index[0] >= 1_048_576) throw new IllegalStateException("La exportacion supera el limite de filas de Excel");
                Row row = sheet.createRow(index[0]++);
                String[] values = values(producto);
                for (int i = 0; i < values.length; i++) row.createCell(i).setCellValue(values[i]);
                row.getCell(0).setCellValue(producto.idProducto());
                row.getCell(5).setCellValue(producto.costo().doubleValue());
                row.getCell(6).setCellValue(producto.precioventa().doubleValue());
                row.getCell(7).setCellValue(producto.precioSinIva().doubleValue());
                row.getCell(9).setCellValue(producto.stockActual());
                row.getCell(10).setCellValue(producto.stockMinimo());
            });
            workbook.write(output);
            return output.toByteArray();
        }
    }

    public byte[] csv(String search, Long categoria, Boolean estado) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PrintWriter writer = new PrintWriter(output, false, StandardCharsets.UTF_8)) {
            writer.println(String.join(",", HEADERS));
            productos.recorrerProductos(search, categoria, estado, producto -> {
                String[] values = values(producto);
                for (int i = 0; i < values.length; i++) {
                    if (i > 0) writer.print(',');
                    writer.print('"');
                    writer.print(seguroCsv(values[i]).replace("\"", "\"\""));
                    writer.print('"');
                }
                writer.println();
            });
        }
        return output.toByteArray();
    }

    private String[] values(ProductoResponse p) {
        return new String[]{String.valueOf(p.idProducto()), p.nombre(), p.categoria().nombre(),
                Objects.toString(p.codigoBarras(), ""), p.descripcion(), p.costo().toPlainString(),
                p.precioventa().toPlainString(), p.precioSinIva().toPlainString(), p.iva().name(),
                String.valueOf(p.stockActual()), String.valueOf(p.stockMinimo()),
                Boolean.TRUE.equals(p.estado()) ? "Activo" : "Inactivo", Objects.toString(p.codigoInterno(), ""),
                p.unidadMedida(), p.tratamientoIva() == null ? "PENDIENTE" : p.tratamientoIva().codigo()};
    }

    private String seguroCsv(String value) {
        String text = Objects.requireNonNullElse(value, "");
        String trimmed = text.stripLeading();
        return !trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0 ? "'" + text : text;
    }
}
