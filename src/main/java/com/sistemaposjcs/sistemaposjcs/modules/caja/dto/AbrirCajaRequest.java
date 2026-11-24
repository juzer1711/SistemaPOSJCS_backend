package com.sistemaposjcs.sistemaposjcs.modules.caja.dto;

import java.math.BigDecimal;

public record AbrirCajaRequest(Long idUsuario, BigDecimal montoInicial) {}
