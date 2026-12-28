package biz.craftline.server.feature.ordermanagement.infra.repository;

import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;

@Repository
public interface BookingDetailsRepository extends JpaRepository<BookingDetailsEntity, Long> {
    
    List<BookingDetailsEntity> findByStoreId(Long storeId);

    List<BookingDetailsEntity> findByStoreIdIn(List<Long> storeIds);

    List<BookingDetailsEntity> findByCustomerId(Long customerId);
    
    List<BookingDetailsEntity> findByStoreIdAndBookingStatus(Long storeId, String bookingStatus);
    
    List<BookingDetailsEntity> findByStoreIdAndAppointmentDateBetween(Long storeId, Date startDate, Date endDate);
    
    @org.springframework.data.jpa.repository.Query("""
            select b from BookingDetailsEntity b where b.staffId = :staffId or exists
            (select s.id from BookingServiceEntity s where s.bookingId = b.id and s.staffId = :staffId)
            """)
    List<BookingDetailsEntity> findByStaffId(@org.springframework.data.repository.query.Param("staffId") Long staffId);

    // Serialize competing reservations, including when no appointment yet exists.
    @org.springframework.data.jpa.repository.Query(value = "SELECT id FROM membership WHERE id = ?1 FOR UPDATE", nativeQuery = true)
    Long lockEmployee(Long id);

    @org.springframework.data.jpa.repository.Query(value = "SELECT id FROM booking_details WHERE id = ?1 FOR UPDATE", nativeQuery = true)
    Long lockBooking(Long id);
    
    List<BookingDetailsEntity> findByStoreIdAndStaffIdAndAppointmentDate(Long storeId, Long staffId, Date appointmentDate);
    
    List<BookingDetailsEntity> findByServiceId(Long serviceId);
}

