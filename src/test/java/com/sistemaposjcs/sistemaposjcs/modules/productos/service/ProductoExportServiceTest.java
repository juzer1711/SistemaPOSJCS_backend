package com.sistemaposjcs.sistemaposjcs.modules.productos.service;

import com.sistemaposjcs.sistemaposjcs.modules.productos.dto.ProductoResponse;
import com.sistemaposjcs.sistemaposjcs.modules.productos.model.IVA;
import java.math.BigDecimal;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class ProductoExportServiceTest {
    @Test void csvEscapaComillasComasYFormulasSinPerderCerosDelCodigo() {
        ProductoService productos = preparar();
        String csv = new String(new ProductoExportService(productos).csv(null, null, true), StandardCharsets.UTF_8);
        assertTrue(csv.contains("\"'=SUM(1,2)\""));
        assertTrue(csv.contains("\"00123456\""));
        assertTrue(csv.contains("\"Con \"\"comillas\"\"\""));
        assertTrue(csv.contains("\"PENDIENTE\""));
    }

    @Test void excelGeneradoPuedeAbrirseYConservaCodigosComoTexto() throws Exception {
        byte[] bytes = new ProductoExportService(preparar()).excel(null, null, true);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals("00123456", workbook.getSheetAt(0).getRow(1).getCell(3).getStringCellValue());
            assertEquals("PENDIENTE", workbook.getSheetAt(0).getRow(1).getCell(14).getStringCellValue());
        }
    }

    private ProductoService preparar() {
        ProductoService productos = mock(ProductoService.class);
        doAnswer(invocation -> {
            Consumer<ProductoResponse> consumer = invocation.getArgument(3);
            consumer.accept(new ProductoResponse(1L, "=SUM(1,2)", new ProductoResponse.CategoriaResponse(1L, "Papeleria"),
                    "00123456", null, "Con \"comillas\"", BigDecimal.ONE, BigDecimal.TEN, IVA.IVA_0,
                    BigDecimal.TEN, 0, 0, true, "UNIDAD", null));
            return null;
        }).when(productos).recorrerProductos(isNull(), isNull(), eq(true), any());
        return productos;
    }
}
