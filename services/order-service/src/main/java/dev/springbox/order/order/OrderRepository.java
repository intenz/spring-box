package dev.springbox.order.order;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {

    Optional<OrderEntity> findByBuyerSubAndIdempotencyKey(String buyerSub, String idempotencyKey);

    List<OrderEntity> findByBuyerSubOrderByCreatedAtDesc(String buyerSub);

    List<OrderEntity> findDistinctByItemsSellerSubOrderByCreatedAtDesc(String sellerSub);

    List<OrderEntity> findAllByOrderByCreatedAtDesc();
}
