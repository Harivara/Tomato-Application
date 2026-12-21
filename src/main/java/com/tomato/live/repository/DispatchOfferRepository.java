package com.tomato.live.repository;

import com.tomato.live.domain.DispatchOffer;
import com.tomato.live.domain.OfferStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DispatchOfferRepository extends JpaRepository<DispatchOffer, String> {

  List<DispatchOffer> findByRiderIdAndStatus(String riderId, OfferStatus status);

  Optional<DispatchOffer> findByOrderIdAndStatus(String orderId, OfferStatus status);

  List<DispatchOffer> findByStatusAndExpiresAtBefore(OfferStatus status, Instant instant);

  List<DispatchOffer> findByOrderId(String orderId);
}
