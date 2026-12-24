package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.ordermanagement.domain.model.PackageContent;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

public final class PackageContentsJson {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<PackageContent>> TYPE = new TypeReference<>() {};

    private PackageContentsJson() {}

    public static String write(List<PackageContent> contents) {
        if (contents == null || contents.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(contents);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not store package contents", ex);
        }
    }

    public static List<PackageContent> read(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<PackageContent> contents = MAPPER.readValue(json, TYPE);
            return contents == null ? List.of() : contents;
        } catch (Exception ex) {
            return List.of();
        }
    }
}
