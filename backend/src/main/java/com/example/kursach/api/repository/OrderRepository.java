package com.example.kursach.api.repository;

import com.example.kursach.api.entity.Order;
import com.example.kursach.api.entity.WorkMode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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
            WHERE o.deleted = false
              AND (:query = '' OR LOCATE(:query, CAST(CONCAT_WS(' ', o.title, o.description, o.city,
                    CAST(o.payout AS String), o.searchKeywords,
                    CASE WHEN o.workMode = REMOTE THEN 'Дистанционно' ELSE 'На месте' END) AS String)) > 0)
              AND (:city = '' OR o.city = :city)
              AND (:minPrice IS NULL OR o.payout >= :minPrice)
              AND (:maxPrice IS NULL OR o.payout <= :maxPrice)
              AND (:workMode IS NULL OR o.workMode = :workMode)
              AND (:employerId IS NULL OR o.employer.id = :employerId)
            ORDER BY o.publishedOn DESC, o.id DESC
            """)
    List<Order> findByFilters(@Param("query") String query, @Param("city") String city,
                              @Param("minPrice") Integer minPrice, @Param("maxPrice") Integer maxPrice,
                              @Param("workMode") WorkMode workMode, @Param("employerId") Long employerId);

    @Query("""
            SELECT DISTINCT o.city FROM Order o
            WHERE o.deleted = false AND o.city IS NOT NULL AND o.city <> '' ORDER BY o.city
            """)
    List<String> findCities();

    Optional<Order> findByEmployer_IdAndSubmissionId(Long employerId, String submissionId);

    Optional<Order> findByIdAndDeletedFalse(long id);

    Optional<Order> findByIdAndEmployer_IdAndDeletedFalse(long id, long employerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.deleted = false")
    Optional<Order> findActiveForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.deleted = false AND o.employer.id = :employerId")
    Optional<Order> findOwnedForUpdate(@Param("id") long id, @Param("employerId") long employerId);

    @Query(value = """
            SELECT image AS imageBytes, COALESCE(image_content_type, 'image/png') AS contentType
            FROM orders WHERE id = :orderId AND deleted = FALSE AND image IS NOT NULL
            """, nativeQuery = true)
    Optional<OrderImage> findOrderImage(@Param("orderId") long orderId);

    @Modifying
    @Query(value = """
            UPDATE orders SET image = :bytes, image_content_type = :contentType WHERE id = :orderId
            """, nativeQuery = true)
    void updateImage(@Param("orderId") long orderId, @Param("bytes") byte[] bytes,
                     @Param("contentType") String contentType);

    @Modifying
    @Query(value = "UPDATE orders SET image = NULL, image_content_type = NULL WHERE id = :id", nativeQuery = true)
    void removeImage(@Param("id") long id);

    interface OrderImage {
        byte[] getImageBytes();

        String getContentType();
    }
}
