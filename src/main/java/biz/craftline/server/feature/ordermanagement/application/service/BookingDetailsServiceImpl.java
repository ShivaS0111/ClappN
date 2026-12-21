package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.ordermanagement.domain.service.BookingDetailsService;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.mapper.BookingDetailsEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class BookingDetailsServiceImpl implements BookingDetailsService {
    private final BookingDetailsRepository repository;
    private final SecurityContextService securityContextService;

    @Autowired
    public BookingDetailsServiceImpl(BookingDetailsRepository repository,
                                     SecurityContextService securityContextService) {
        this.repository = repository;
        this.securityContextService = securityContextService;
    }

    @Override
    public boolean canAssignStaff(Long storeId, Long staffId) {
        securityContextService.validateStoreAccess(storeId);
        try {
            securityContextService.requireBookingStaff(storeId, staffId);
            return true;
        } catch (IllegalArgumentException unavailable) {
            return false;
        }
    }

    @Override
    public List<BookingDetails> getAllBookingDetails() {
        List<Long> storeIds = securityContextService.getAccessibleStoreIds();
        if (storeIds == null) {
            return repository.findAll().stream()
                    .map(BookingDetailsEntityMapper::toModel)
                    .collect(Collectors.toList());
        }
        if (storeIds.isEmpty()) {
            return List.of();
        }
        return repository.findByStoreIdIn(storeIds).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList());
    }

    @Override
    public BookingDetails getBookingDetails(Long id) {
        BookingDetails details = repository.findById(id)
                .map(BookingDetailsEntityMapper::toModel)
                .orElse(null);
        if (details != null) {
            securityContextService.validateStoreAccess(details.getStoreId());
        }
        return details;
    }

    @Override
    @Transactional
    public BookingDetails addBookingDetails(BookingDetails bookingDetails) {
        securityContextService.validateStoreAccess(bookingDetails.getStoreId());
        securityContextService.requireOperationalStore(bookingDetails.getStoreId());
        securityContextService.requireBookingStaff(bookingDetails.getStoreId(), bookingDetails.getStaffId());
        if (bookingDetails.getBookingStatus() == null) {
            bookingDetails.setBookingStatus("PENDING");
        }
        BookingDetailsEntity entity = BookingDetailsEntityMapper.toEntity(bookingDetails);
        BookingDetailsEntity saved = repository.save(entity);
        return BookingDetailsEntityMapper.toModel(saved);
    }

    @Override
    @Transactional
    public BookingDetails updateBookingDetails(Long id, BookingDetails bookingDetails) {
        BookingDetailsEntity existing = repository.findById(id).orElse(null);
        if (existing == null) return null;
        securityContextService.validateStoreAccess(existing.getStoreId());
        securityContextService.requireOperationalStore(existing.getStoreId());
        if (bookingDetails.getStoreId() == null) bookingDetails.setStoreId(existing.getStoreId());
        if (!java.util.Objects.equals(existing.getStoreId(), bookingDetails.getStoreId())) {
            securityContextService.requireOperationalStore(bookingDetails.getStoreId());
            securityContextService.validateStoreAccess(bookingDetails.getStoreId());
        }
        BookingDetailsEntity entity = BookingDetailsEntityMapper.toEntity(bookingDetails);
        securityContextService.requireBookingStaff(entity.getStoreId(), entity.getStaffId());
        entity.setId(id);
        BookingDetailsEntity saved = repository.save(entity);
        return BookingDetailsEntityMapper.toModel(saved);
    }

    @Override
    @Transactional
    public void deleteBookingDetails(Long id) {
        repository.findById(id).ifPresent(entity -> {
            securityContextService.validateStoreAccess(entity.getStoreId());
            securityContextService.requireOperationalStore(entity.getStoreId());
            repository.deleteById(id);
        });
    }

    @Override
    public List<BookingDetails> getBookingsByStoreId(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        return repository.findByStoreId(storeId).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList());
    }

    @Override
    public List<BookingDetails> getBookingsByCustomerId(Long customerId) {
        List<BookingDetails> bookings = repository.findByCustomerId(customerId).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList());
        List<Long> accessible = securityContextService.getAccessibleStoreIds();
        if (accessible == null) {
            return bookings;
        }
        return bookings.stream()
                .filter(b -> b.getStoreId() != null && accessible.contains(b.getStoreId()))
                .collect(Collectors.toList());
    }

    @Override
    public List<BookingDetails> getBookingsByStoreAndStatus(Long storeId, String status) {
        securityContextService.validateStoreAccess(storeId);
        return repository.findByStoreIdAndBookingStatus(storeId, status).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList());
    }

    @Override
    public List<BookingDetails> getBookingsByStoreAndDateRange(Long storeId, Date startDate, Date endDate) {
        securityContextService.validateStoreAccess(storeId);
        return repository.findByStoreIdAndAppointmentDateBetween(storeId, startDate, endDate).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList());
    }

    @Override
    public List<BookingDetails> getBookingsByStaffId(Long staffId) {
        List<BookingDetails> bookings = repository.findByStaffId(staffId).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList());
        List<Long> accessible = securityContextService.getAccessibleStoreIds();
        if (accessible == null) {
            return bookings;
        }
        return bookings.stream()
                .filter(b -> b.getStoreId() != null && accessible.contains(b.getStoreId()))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public BookingDetails updateBookingStatus(Long id, String status) {
        return repository.findById(id).map(entity -> {
            securityContextService.validateStoreAccess(entity.getStoreId());
            securityContextService.requireOperationalStore(entity.getStoreId());
            if (!"CANCELLED".equalsIgnoreCase(status)) securityContextService.requireBookingStaff(entity.getStoreId(), entity.getStaffId());
            entity.setBookingStatus(status);
            BookingDetailsEntity saved = repository.save(entity);
            return BookingDetailsEntityMapper.toModel(saved);
        }).orElse(null);
    }
}
