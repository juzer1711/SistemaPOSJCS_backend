package com.sistemaposjcs.sistemaposjcs.modules.clientes.dto;

import com.sistemaposjcs.sistemaposjcs.model.Enum.TipoDocumento;

public record ClienteSelectorResponse(Long idCliente, String nombreVisible,
                                      TipoDocumento tipoDocumento, String documento) {}
