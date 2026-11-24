package com.sistemaposjcs.sistemaposjcs.modules.caja.dto;

import com.sistemaposjcs.sistemaposjcs.modules.caja.model.ResultadoCierre;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CierreCajaResponse(
        Long idCaja, Long idUsuarioCierre, LocalDateTime fechaCierre, String observacionCierre,
        ResultadoCierre resultadoCierre, BigDecimal efectivoEsperado, BigDecimal transferenciaEsperada,
        BigDecimal efectivoReal, BigDecimal transferenciaReal, BigDecimal diferenciaEfectivo,
        BigDecimal diferenciaTransferencia, BigDecimal montoFinal) {}
