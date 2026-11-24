package com.sistemaposjcs.sistemaposjcs.modules.productos.repository;

import com.sistemaposjcs.sistemaposjcs.modules.productos.model.TratamientoIva;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** No expone operaciones de escritura del catalogo fiscal. */
public interface TratamientoIvaRepository extends Repository<TratamientoIva, String> {
    Optional<TratamientoIva> findById(String codigo);
    List<TratamientoIva> findByActivoTrueOrderByCodigoAsc();
}
