package com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model;

/** Catálogo persistido por la migración SQL. */
public record AccionModulo(Long idAccion, Long moduloId, String codigo, String nombre, String descripcion, boolean activa) {}
