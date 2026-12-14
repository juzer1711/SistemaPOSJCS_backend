package com.sistemaposjcs.sistemaposjcs.modules.clientes.controller;

import com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation.*;

import com.sistemaposjcs.sistemaposjcs.modules.clientes.dto.ClienteDTO;
import com.sistemaposjcs.sistemaposjcs.modules.clientes.dto.ClienteRequest;
import com.sistemaposjcs.sistemaposjcs.modules.clientes.dto.ClienteSelectorResponse;
import com.sistemaposjcs.sistemaposjcs.model.Cliente;
import com.sistemaposjcs.sistemaposjcs.modules.clientes.service.ClienteService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@RestController
@ModuloProtegido("CLIENTES")
@RequestMapping("/api/clientes")

public class ClienteController {

    private final ClienteService clienteService;

    public ClienteController(ClienteService clienteService) {
        this.clienteService = clienteService;
    }

    // 1. ACTIVOS con paginación
    @GetMapping
    public Page<ClienteDTO> getActiveClientes(Pageable pageable) {
        return clienteService.getActiveClientes(pageable)
            .map(c -> mapToDTO(c));
    }

    // 2. INACTIVOS con paginación
    @GetMapping("/inactivos")
    public Page<ClienteDTO> getInactiveClientes(Pageable pageable) {
        return clienteService.getInactiveClientes(pageable)
            .map(c -> mapToDTO(c));
    }

    // 3. GET BY ID
    @GetMapping("/{id}")
    public ResponseEntity<ClienteDTO> getClienteById(@PathVariable Long id) {
        return ResponseEntity.ok(mapToDTO(clienteService.getClienteById(id)));
    }

    // 4. CREATE
    @PostMapping
    public ResponseEntity<ClienteDTO> createCliente(@Valid @RequestBody ClienteRequest request) {
        return ResponseEntity.ok(mapToDTO(clienteService.crear(request)));
    }

    // 5. UPDATE
    @PutMapping("/{id}")
    public ResponseEntity<ClienteDTO> updateCliente(
            @PathVariable Long id,
            @Valid @RequestBody ClienteRequest request
    ) {
        return ResponseEntity.ok(mapToDTO(clienteService.actualizar(id, request)));
    }

    // 6. DESACTIVAR
    @DeleteMapping("/desactivar/{id}")
    @AccionRequerida("ACTUALIZACION")
    public ResponseEntity<Void> desactivarCliente(@PathVariable Long id) {
        clienteService.desactivarCliente(id);
        return ResponseEntity.noContent().build();
    }

    // 7. ACTIVAR
    @PutMapping("/activar/{id}")
    public ResponseEntity<ClienteDTO> activarCliente(@PathVariable Long id) {
        return ResponseEntity.ok(mapToDTO(clienteService.activarCliente(id)));
    }

    @GetMapping("/search")
    public Page<ClienteDTO> searchClientes(
        Pageable pageable,
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String tipoCliente,
        @RequestParam(required = false) String tipoDocumento,
        @RequestParam(required = false) Boolean estado
    ) {
        return clienteService.searchClientes(
            pageable, search, tipoCliente, tipoDocumento, estado
        ).map(c -> mapToDTO(c));
    }

    @GetMapping("/selector")
    @AccionRequerida("CONSULTA_SELECTOR")
    public Page<ClienteSelectorResponse> selector(
            Pageable pageable,
            @RequestParam(required = false) String search) {
        return clienteService.searchClientes(pageable, search, null, null, true)
                .map(c -> new ClienteSelectorResponse(c.getIdCliente(), c.getNombreCompleto(),
                        c.getTipoDocumento(), c.getDocumento()));
    }

    // Mapper para no repetir código
    private ClienteDTO mapToDTO(Cliente c) {
        return new ClienteDTO(
            c.getIdCliente(),
            c.getTipoCliente(),
            c.getPrimerNombre(),
            c.getSegundoNombre(),
            c.getPrimerApellido(),
            c.getSegundoApellido(),
            c.getRazonSocial(),
            c.getIdentificadorNit(),
            c.getTipoDocumento(),
            c.getDocumento(),
            c.getEmail(),
            c.getTelefono(),
            c.getDireccion(),
            c.getEstado()
        );
    }
}
