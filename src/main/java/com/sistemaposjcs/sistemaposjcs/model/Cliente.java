package com.sistemaposjcs.sistemaposjcs.model;

import com.sistemaposjcs.sistemaposjcs.model.Enum.TipoCliente;
import com.sistemaposjcs.sistemaposjcs.model.Enum.TipoDocumento;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import jakarta.validation.constraints.Pattern;
import com.sistemaposjcs.sistemaposjcs.validation.ValidCliente;

@ValidCliente
@Entity
@Table(name = "clientes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cliente")
    private Long idCliente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoCliente tipoCliente;

    // ======================
    //    PERSONA NATURAL
    // ======================

    @Pattern(regexp = "^[A-Za-zÁÉÍÓÚáéíóúÑñ ]+$", message = "El primer nombre solo puede contener letras")
    @Column(nullable = true)
    private String primerNombre;

    @Pattern(regexp = "^$|^[A-Za-zÁÉÍÓÚáéíóúÑñ ]+$", message = "El segundo nombre solo puede contener letras")
    @Column(nullable = true)
    private String segundoNombre;

    @Pattern(regexp = "^[A-Za-zÁÉÍÓÚáéíóúÑñ ]+$", message = "El primer apellido solo puede contener letras")
    @Column(nullable = true)
    private String primerApellido;

    @Pattern(regexp = "^$|^[A-Za-zÁÉÍÓÚáéíóúÑñ ]+$", message = "El segundo apellido solo puede contener letras")
    @Column(nullable = true)
    private String segundoApellido;

    // ======================
    //        EMPRESA
    // ======================
    
    @Pattern(regexp = "^[A-Za-z0-9ÁÉÍÓÚáéíóúÑñ .,&-]+$", message = "La razón social contiene caracteres inválidos")
    @Column(nullable = true)
    private String razonSocial;

    @Pattern(regexp = "^[0-9]$", message = "El DV del NIT debe ser un solo dígito")
    @Column(nullable = true, length = 1)
    private String identificadorNit;

    // ======================
    //         COMÚNES
    // ======================

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoDocumento tipoDocumento;

    @NotBlank(message = "El documento es obligatorio")
    @Pattern(regexp = "^[A-Za-z0-9]{4,20}$", message = "El documento debe contener entre 4 y 20 caracteres alfanuméricos")
    @Column(nullable = false, length = 20)
    private String documento;

    @Email(message = "El correo no tiene un formato válido")
    @Column(nullable = true, length = 255)
    private String email;

    @Size(max = 15, message = "El teléfono no debe tener más de 15 caracteres")
    @Column(length = 15)
    private String telefono;

    private String direccion;

    @Column(nullable = false)
    private Boolean estado = true;

    public String getNombreCompleto() {
    if (this.tipoCliente == TipoCliente.EMPRESA) {
        return this.razonSocial;
    } else {
        StringBuilder nombre = new StringBuilder();

        if (primerNombre != null) nombre.append(primerNombre).append(" ");
        if (segundoNombre != null) nombre.append(segundoNombre).append(" ");
        if (primerApellido != null) nombre.append(primerApellido).append(" ");
        if (segundoApellido != null) nombre.append(segundoApellido).append(" ");

        return nombre.toString().trim();
    }
}

}

