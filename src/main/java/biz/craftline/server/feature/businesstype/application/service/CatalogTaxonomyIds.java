package biz.craftline.server.feature.businesstype.application.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public final class CatalogTaxonomyIds {
    private CatalogTaxonomyIds() {}

    public static List<Long> resolve(List<Long> ids, Long singleId) {
        LinkedHashSet<Long> resolved = new LinkedHashSet<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id != null && id > 0) {
                    resolved.add(id);
                }
            }
        }
        if (resolved.isEmpty() && singleId != null && singleId > 0) {
            resolved.add(singleId);
        }
        return new ArrayList<>(resolved);
    }
}
