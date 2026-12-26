package biz.craftline.server.feature.ordermanagement.infra.repository;

import biz.craftline.server.feature.ordermanagement.infra.entity.BookingServiceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BookingServiceRepository extends JpaRepository<BookingServiceEntity, Long> {
    List<BookingServiceEntity> findByBookingIdOrderById(Long bookingId);

    List<BookingServiceEntity> findByBookingIdIn(Collection<Long> bookingIds);

    void deleteByBookingId(Long bookingId);
}
