package biz.craftline.server.feature.businesstype.domain.model;

public record GstDefaults(String gstMode, Double gstPercentage, Double cgstPercentage, Double sgstPercentage) {
    public GstDefaults {
        if ("NONE".equals(gstMode)) {
            gstPercentage = null;
            cgstPercentage = null;
            sgstPercentage = null;
        } else {
            if (!"EXTRA".equals(gstMode) && !"INCLUDED".equals(gstMode)) {
                throw new IllegalArgumentException("Select a valid GST mode");
            }
            boolean split = cgstPercentage != null || sgstPercentage != null;
            double total = split ? checkedRate(cgstPercentage) + checkedRate(sgstPercentage)
                    : checkedRate(gstPercentage);
            if (total <= 0 || total > 100) {
                throw new IllegalArgumentException("Enter a positive GST rate up to 100%");
            }
            gstPercentage = total;
        }
    }

    private static double checkedRate(Double value) {
        if (value == null || !Double.isFinite(value) || value < 0 || value > 100) {
            throw new IllegalArgumentException("Enter a valid GST rate for each component");
        }
        return value;
    }
}
