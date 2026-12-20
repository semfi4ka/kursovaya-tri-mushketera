package com.example.kursach.api.repository;

import com.example.kursach.api.entity.Order;
import com.example.kursach.api.entity.WorkMode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository
        extends JpaRepository<Order, Long> {

    @Query("""
            SELECT o FROM Order o
            WHERE (:query = '' OR LOCATE(:query, CAST(CONCAT_WS(' ', o.title, o.description, o.city,
                    CAST(o.payout AS String), o.searchKeywords,
                    CASE WHEN o.workMode = REMOTE THEN 'Дистанционно' ELSE 'На месте' END) AS String)) > 0)
              AND (:city = '' OR o.city = :city)
              AND (:minPrice IS NULL OR o.payout >= :minPrice)
              AND (:maxPrice IS NULL OR o.payout <= :maxPrice)
              AND (:workMode IS NULL OR o.workMode = :workMode)
            ORDER BY o.publishedOn DESC, o.id DESC
            """)
    List<Order> findByFilters(@Param("query") String query, @Param("city") String city,
                              @Param("minPrice") Integer minPrice, @Param("maxPrice") Integer maxPrice,
                              @Param("workMode") WorkMode workMode);

    @Query("SELECT DISTINCT o.city FROM Order o WHERE o.city IS NOT NULL AND o.city <> '' ORDER BY o.city")
    List<String> findCities();

    @Query(value = "SELECT image FROM orders WHERE id = :orderId AND image IS NOT NULL", nativeQuery = true)
    Optional<byte[]> findOrderImage(@Param("orderId") long orderId);
}
