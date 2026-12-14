package com.sistemaposjcs.sistemaposjcs.modules.clientes.dto;

import com.sistemaposjcs.sistemaposjcs.model.Enum.TipoCliente;
import com.sistemaposjcs.sistemaposjcs.model.Enum.TipoDocumento;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ClienteRequest(
        @NotNull TipoCliente tipoCliente,
        String primerNombre, String segundoNombre,
        String primerApellido, String segundoApellido,
        String razonSocial, String identificadorNit,
        @NotNull TipoDocumento tipoDocumento,
        @NotBlank @Size(max = 20) String documento,
        @Email @Size(max = 255) String email,
        @Size(max = 15) String telefono,
        @Size(max = 255) String direccion) {}
