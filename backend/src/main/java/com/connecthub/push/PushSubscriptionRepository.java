package com.connecthub.push;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {
    Optional<PushSubscription> findByEndpointHash(String endpointHash);
    List<PushSubscription> findAllByUser_Id(Long userId);
    void deleteByEndpointHashAndUser_Id(String endpointHash, Long userId);
}
