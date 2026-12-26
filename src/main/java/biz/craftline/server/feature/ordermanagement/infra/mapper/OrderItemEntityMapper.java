package biz.craftline.server.feature.ordermanagement.infra.mapper;

import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;

public class OrderItemEntityMapper {
    public static OrderItemEntity toEntity(OrderItem model) {
        if (model == null) return null;
        OrderItemEntity entity = new OrderItemEntity();
        entity.setId(model.getId());
        entity.setItemType(model.getItemType());
        entity.setItemId(model.getItemIId());
        entity.setQuantity(model.getQuantity());
        entity.setTermMonths(model.getTermMonths());
        entity.setPrice(model.getPrice());
        // Item details & pricing
        entity.setItemName(model.getItemName());
        entity.setPackageContents(biz.craftline.server.feature.ordermanagement.application.service.PackageContentsJson.write(model.getPackageContents()));
        entity.setGstMode(model.getGstMode());
        entity.setGstPercentage(model.getGstPercentage());
        entity.setGstAmount(model.getGstAmount());
        entity.setSgstPercentage(model.getSgstPercentage());
        entity.setCgstPercentage(model.getCgstPercentage());
        entity.setDiscountAmount(model.getDiscountAmount());
        entity.setDiscountType(model.getDiscountType());
        entity.setHsnSac(model.getHsnSac());
        entity.setTaxClassification(model.getTaxClassification());
        entity.setVirtualProductDetails(VirtualProductDetailsEntityMapper.toEntity(model.getVirtualProductDetails()));
        entity.setBookingDetails(BookingDetailsEntityMapper.toEntity(model.getBookingDetails()));
        entity.setDeliveryInfo(DeliveryInfoEntityMapper.toEntity(model.getDeliveryInfo()));

        return entity;
    }

    public static OrderItem toModel(OrderItemEntity entity) {
        if (entity == null) return null;
        OrderItem model = new OrderItem();
        model.setId(entity.getId());
        model.setItemType(entity.getItemType());
        model.setItemIId(entity.getItemId());
        model.setQuantity(entity.getQuantity());
        model.setTermMonths(entity.getTermMonths());
        model.setPrice(entity.getPrice());
        // Item details & pricing
        model.setItemName(entity.getItemName());
        model.setPackageContents(biz.craftline.server.feature.ordermanagement.application.service.PackageContentsJson.read(entity.getPackageContents()));
        model.setGstMode(entity.getGstMode());
        model.setGstPercentage(entity.getGstPercentage());
        model.setGstAmount(entity.getGstAmount());
        model.setSgstPercentage(entity.getSgstPercentage());
        model.setCgstPercentage(entity.getCgstPercentage());
        model.setDiscountAmount(entity.getDiscountAmount());
        model.setHsnSac(entity.getHsnSac());
        model.setTaxClassification(entity.getTaxClassification());
        model.setBillDiscountShare(entity.getBillDiscountShare());
        model.setDiscountType(entity.getDiscountType());
        model.setVirtualProductDetails(VirtualProductDetailsEntityMapper.toModel(entity.getVirtualProductDetails()));
        model.setBookingDetails(BookingDetailsEntityMapper.toModel(entity.getBookingDetails()));
        model.setDeliveryInfo(DeliveryInfoEntityMapper.toModel(entity.getDeliveryInfo()));
        return model;
    }
}

