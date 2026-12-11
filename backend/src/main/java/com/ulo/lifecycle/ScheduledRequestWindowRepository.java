package com.ulo.lifecycle;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ScheduledRequestWindowRepository extends JpaRepository<ScheduledRequestWindow, Long> {

    Optional<ScheduledRequestWindow> findByWindowKey(String windowKey);

    List<ScheduledRequestWindow> findAllByWindowBucketOrderBySlotIndexAsc(String windowBucket);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM ScheduledRequestWindow w WHERE w.windowKey = :windowKey")
    Optional<ScheduledRequestWindow> findByWindowKeyForUpdate(@Param("windowKey") String windowKey);
}
