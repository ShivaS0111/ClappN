package biz.craftline.server.feature.businesstype.application.service;

public final class CatalogMrp {
    private CatalogMrp() {
    }

    public static void validate(Number mrp, Number sellingPrice) {
        if (mrp == null) {
            return;
        }
        double mrpValue = mrp.doubleValue();
        if (!Double.isFinite(mrpValue) || mrpValue < 0) {
            throw new IllegalArgumentException("MRP cannot be negative");
        }
        if (sellingPrice == null) {
            return;
        }
        double selling = sellingPrice.doubleValue();
        if (Double.isFinite(selling) && selling > mrpValue) {
            throw new IllegalArgumentException("Selling price cannot exceed MRP");
        }
    }
}
