package com.ulo.lifecycle;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HrEventRepository extends JpaRepository<HrEvent, Long> {

    Optional<HrEvent> findByEventId(String eventId);

    boolean existsByEventId(String eventId);

    List<HrEvent> findAllByStatusOrderByCreatedAtDesc(HrEventStatus status);

    List<HrEvent> findTop50ByOrderByCreatedAtDesc();
}
