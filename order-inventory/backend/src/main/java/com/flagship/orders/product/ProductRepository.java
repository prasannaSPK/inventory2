package com.flagship.orders.product;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findBySku(String sku);

    @Query("select p from Product p where p.active = true and "
            + "(:q is null or lower(p.name) like lower(concat('%', cast(:q as string), '%')) "
            + "or lower(p.sku) like lower(concat('%', cast(:q as string), '%')))")
    Page<Product> searchActive(@Param("q") String q, Pageable pageable);

    /**
     * Atomic, race-free stock reservation. The WHERE clause re-checks availability inside the
     * same statement that decrements it, so PostgreSQL's row lock serialises concurrent buyers:
     * the second transaction re-evaluates {@code stock >= :qty} after the first commits and
     * updates 0 rows. Returns the number of rows updated (1 = reserved, 0 = insufficient stock).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE products SET stock = stock - :qty, version = version + 1, updated_at = now() "
            + "WHERE id = :id AND active = TRUE AND stock >= :qty", nativeQuery = true)
    int decrementStock(@Param("id") long id, @Param("qty") int qty);
}
