package com.sistemaposjcs.sistemaposjcs.modules.categorias.repository;

import com.sistemaposjcs.sistemaposjcs.modules.categorias.model.Categoria;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface CategoriaRepository extends JpaRepository<Categoria, Long>, JpaSpecificationExecutor<Categoria> {
    @Query("select c from Categoria c where lower(trim(c.nombre)) = lower(:nombre)")
    Optional<Categoria> findByNombreNormalizado(@Param("nombre") String nombre);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Categoria c where c.id = :id")
    Optional<Categoria> findByIdForUpdate(@Param("id") Long id);
}
