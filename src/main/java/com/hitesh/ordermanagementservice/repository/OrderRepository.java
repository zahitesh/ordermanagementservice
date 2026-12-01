package com.hitesh.ordermanagementservice.repository;

import com.hitesh.ordermanagementservice.model.Order;
import com.hitesh.ordermanagementservice.model.OrderStatus;
import com.hitesh.ordermanagementservice.model.UserVerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findByOrderNumber(String orderNumber);

    Optional<Order> findByTrackingNumber(String trackingNumber);

    Page<Order> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    Page<Order> findByUserIdAndStatusOrderByCreatedAtDesc(String userId, OrderStatus status, Pageable pageable);

    List<Order> findByUserIdOrderByCreatedAtDesc(String userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Order o
            SET o.userVerified = :verified,
                o.userVerificationStatus = :status,
                o.userEmail = COALESCE(o.userEmail, :userEmail),
                o.updatedAt = :now
            WHERE o.userId = :userId
            """)
    int updateUserVerificationForUser(
            @Param("userId") String userId,
            @Param("verified") boolean verified,
            @Param("status") UserVerificationStatus status,
            @Param("userEmail") String userEmail,
            @Param("now") Instant now
    );
}
