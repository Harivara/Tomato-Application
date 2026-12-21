package com.tomato.live.repository;

import com.tomato.live.domain.FoodOrder;
import com.tomato.live.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<FoodOrder, String> {

  Optional<FoodOrder> findByCustomerIdAndIdempotencyKey(String customerId, String idempotencyKey);

  List<FoodOrder> findByStatus(OrderStatus status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from FoodOrder o where o.id = :id")
  Optional<FoodOrder> findByIdForUpdate(@Param("id") String id);

  long countByRiderIdAndStatusIn(String riderId, List<OrderStatus> statuses);

  List<FoodOrder> findByRiderIdAndStatusIn(String riderId, List<OrderStatus> statuses);
}
