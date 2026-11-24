package com.sistemaposjcs.sistemaposjcs.modules.productos.repository;

import com.sistemaposjcs.sistemaposjcs.modules.productos.model.Producto;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.LockModeType;

public interface ProductoRepository extends JpaRepository<Producto, Long>, JpaSpecificationExecutor<Producto> {
    @Override
    @EntityGraph(attributePaths = {"categoria", "tratamientoIva"})
    Page<Producto> findAll(Specification<Producto> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"categoria", "tratamientoIva"})
    Optional<Producto> findDetalleByIdProducto(Long idProducto);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Producto p where p.idProducto = :id")
    Optional<Producto> findByIdForUpdate(@Param("id") Long id);

    Optional<Producto> findByCodigoInterno(String codigoInterno);
    Optional<Producto> findByCodigoBarras(String codigoBarras);
    Page<Producto> findByEstadoTrue(Pageable pageable);
    Page<Producto> findByEstadoFalse(Pageable pageable);

    long countByEstadoTrue();
    long countByEstadoFalse();

    @Query("""
        SELECT p
        FROM Producto p
        WHERE p.stockMinimo > 0
        AND p.stockActual <= p.stockMinimo
    """)
    List<Producto> findProductosBajoStock();

    @Query("""
        SELECT p
        FROM Producto p
        WHERE p.stockActual <= 0
    """)
    List<Producto> findProductosAgotados();

    Optional<Producto> findTopByEstadoTrueOrderByStockActualDesc();

    Optional<Producto> findFirstByEstadoTrueAndNombreContainingIgnoreCaseOrderByNombreAsc(
            String nombre
    );
    
}
