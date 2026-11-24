package com.sistemaposjcs.sistemaposjcs.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ErrorDeNegocio extends ResponseStatusException {

    private final String codigo;

    public ErrorDeNegocio(HttpStatus estado, String codigo, String mensaje) {
        super(estado, mensaje);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}
