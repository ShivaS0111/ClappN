package biz.craftline.server.feature.ordermanagement.api.mapper;

import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;

public class BookingDetailsDTOMapper {
    public static BookingDetailsDTO toDTO(BookingDetails model) {
        if (model == null) return null;
        return BookingDetailsDTO.builder()
                .id(model.getId())
                .storeId(model.getStoreId())
                .customerId(model.getCustomerId())
                .serviceId(model.getServiceId())
                .serviceIds(model.getServiceIds())
                .addOnIds(model.getAddOnIds())
                .orderItemId(model.getOrderItemId())
                .subscriptionId(model.getSubscriptionId())
                .subscriptionSeatId(model.getSubscriptionSeatId())
                .invoiceId(model.getInvoiceId())
                .payAtBooking(model.getPayAtBooking())
                .appointmentDate(model.getAppointmentDate())
                .appointmentTime(model.getAppointmentTime())
                .locationType(model.getLocationType())
                .address(model.getAddress())
                .meetingLink(model.getMeetingLink())
                .staffId(model.getStaffId())
                .serviceStaff(model.getServiceStaff())
                .bookingStatus(model.getBookingStatus())
                .notes(model.getNotes())
                .durationMinutes(model.getDurationMinutes())
                .customerName(model.getCustomerName())
                .serviceName(model.getServiceName())
                .staffName(model.getStaffName())
                .build();
    }

    public static BookingDetails fromDTO(BookingDetailsDTO dto) {
        if (dto == null) return null;
        return BookingDetails.builder()
                .id(dto.getId())
                .storeId(dto.getStoreId())
                .customerId(dto.getCustomerId())
                .serviceId(dto.getServiceId())
                .serviceIds(dto.getServiceIds())
                .addOnIds(dto.getAddOnIds())
                .orderItemId(dto.getOrderItemId())
                .subscriptionId(dto.getSubscriptionId())
                .subscriptionSeatId(dto.getSubscriptionSeatId())
                .invoiceId(dto.getInvoiceId())
                .payAtBooking(dto.getPayAtBooking())
                .appointmentDate(dto.getAppointmentDate())
                .appointmentTime(dto.getAppointmentTime())
                .locationType(dto.getLocationType())
                .address(dto.getAddress())
                .meetingLink(dto.getMeetingLink())
                .staffId(dto.getStaffId())
                .serviceStaff(dto.getServiceStaff())
                .bookingStatus(dto.getBookingStatus())
                .notes(dto.getNotes())
                .durationMinutes(dto.getDurationMinutes())
                .build();
    }
}

