package com.sistemaposjcs.sistemaposjcs.modules.autorizacion.service;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.dto.*;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.AccionModulo;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.model.PermisoAccion;
import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.repository.*;
import com.sistemaposjcs.sistemaposjcs.modules.reglas.model.Regla;
import com.sistemaposjcs.sistemaposjcs.modules.reglas.repository.ReglaRepository;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class AutorizacionService {
    private final ReglaRepository reglas;
    private final AccionModuloRepository acciones;
    private final PermisoUsuarioAccionRepository permisos;

    public AutorizacionService(ReglaRepository reglas, AccionModuloRepository acciones,
            PermisoUsuarioAccionRepository permisos) {
        this.reglas = reglas;
        this.acciones = acciones;
        this.permisos = permisos;
    }

    public boolean tienePermiso(String username, String modulo, PermisoAccion accion) {
        return accion != null && tieneAccion(username, modulo, accion.name());
    }

    public boolean tieneAccion(String username, String modulo, String accion) {
        if (username == null || username.isBlank() || accion == null) return false;
        if (catalogoDisponible()) return permisos.concedida(username, modulo, accion);
        return general(accion).map(a -> reglas.findByUsuario_UsernameAndModulo_CodigoModulo(username, modulo)
                .map(regla -> permisoGeneral(regla, a)).orElse(false)).orElse(false);
    }

    public void exigirAccion(String username, String modulo, String accion) {
        if (!tieneAccion(username, modulo, accion)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes permiso para realizar esta operación");
        }
    }

    public List<PermisoModuloResponse> permisosDeUsuario(String username) {
        var legacy = reglas.permisosDeUsuario(username);
        if (!catalogoDisponible()) return legacy;
        Map<String, List<String>> concedidas = permisos.concedidas(username).stream().collect(Collectors.groupingBy(
                PermisoUsuarioAccionRepository.Celda::codigoModulo,
                Collectors.mapping(c -> c.accion().codigo(), Collectors.toList())));
        Set<String> modulos = new TreeSet<>(concedidas.keySet());
        legacy.forEach(row -> modulos.add(row.codigoModulo()));
        return modulos.stream().map(modulo -> PermisoModuloResponse.desdeAcciones(
                modulo, concedidas.getOrDefault(modulo, List.of()))).toList();
    }

    public boolean catalogoDisponible() { return acciones.disponible(); }

    public List<AccionModulo> accionesDeModulo(long moduloId) {
        return catalogoDisponible() ? acciones.activas(moduloId) : List.of();
    }

    public Map<Long,List<AccionPermisoResponse>> matriz(long usuarioId, List<Long> moduloIds) {
        return permisos.matriz(usuarioId, moduloIds).stream().collect(Collectors.groupingBy(
                PermisoUsuarioAccionRepository.Celda::moduloId,
                Collectors.mapping(PermisoUsuarioAccionRepository.Celda::accion, Collectors.toList())));
    }

    @Transactional
    public void guardarAccion(long usuarioId, long moduloId, String codigo, boolean concedida) {
        long accionId = acciones.idActivo(moduloId,codigo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Acción no disponible para el módulo"));
        permisos.guardar(usuarioId,accionId,concedida);
    }

    @Transactional
    public void crearAccionesGenerales(long moduloId) {
        if (catalogoDisponible()) acciones.crearGenerales(moduloId);
    }

    @Transactional
    public void sincronizarGenerales(Regla regla, boolean revocar) {
        if (!catalogoDisponible()) return;
        long moduloId = regla.getModulo().getIdModulo(), usuarioId = regla.getUsuario().getIdUsuario();
        for (PermisoAccion accion : PermisoAccion.values()) {
            guardarAccion(usuarioId, moduloId, accion.name(), !revocar && permisoGeneral(regla, accion));
        }
    }

    public static Optional<PermisoAccion> general(String codigo) {
        return Arrays.stream(PermisoAccion.values()).filter(a -> a.name().equals(codigo)).findFirst();
    }

    private boolean permisoGeneral(Regla r, PermisoAccion accion) {
        return switch (accion) {
            case CONSULTA -> r.isReglaConsulta();
            case INSERCION -> r.isReglaInsercion();
            case ACTUALIZACION -> r.isReglaActualizacion();
            case REPORTE -> r.isReglaReporte();
            case DELETE -> r.isReglaDelete();
        };
    }
}
