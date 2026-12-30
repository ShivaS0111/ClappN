package biz.craftline.server.feature.ordermanagement.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Store-chosen delivery fee and optional address areas. Missing rules keep fee 0 and unrestricted delivery. */
@Service
@RequiredArgsConstructor
public class DeliveryRules {
    private static final BigDecimal MAX_FEE = new BigDecimal("99999.99");
    private static final TypeReference<List<String>> AREAS = new TypeReference<>() {};

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public record Rule(BigDecimal fee, List<String> areas) {}

    public Rule read(Long storeId) {
        var rows = jdbc.query("SELECT fee, areas FROM store_delivery_rule WHERE store_id=?",
                (rs, n) -> new Rule(money(rs.getBigDecimal(1)), parse(rs.getString(2))), storeId);
        return rows.isEmpty() ? new Rule(BigDecimal.ZERO.setScale(2), List.of()) : rows.get(0);
    }

    @Transactional
    public Rule save(Long storeId, BigDecimal fee, List<String> areas) {
        Rule rule = new Rule(normalizeFee(fee), normalizeAreas(areas));
        jdbc.update("""
                INSERT INTO store_delivery_rule (store_id, fee, areas) VALUES (?,?,?)
                ON CONFLICT (store_id) DO UPDATE SET fee=EXCLUDED.fee, areas=EXCLUDED.areas
                """, storeId, rule.fee(), write(rule.areas()));
        return rule;
    }

    public BigDecimal charge(Long storeId, String address) {
        Rule rule = read(storeId);
        requireArea(address, rule.areas());
        return rule.fee();
    }

    public void requireArea(Long storeId, String address) {
        requireArea(address, read(storeId).areas());
    }

    static void requireArea(String address, List<String> areas) {
        if (areas == null || areas.isEmpty()) return;
        String text = address == null ? "" : address.toLowerCase(Locale.ROOT);
        boolean match = areas.stream().anyMatch(area -> text.contains(area.toLowerCase(Locale.ROOT)));
        if (!match) throw new IllegalArgumentException("This address is outside the store delivery areas");
    }

    static BigDecimal normalizeFee(BigDecimal fee) {
        if (fee == null) return BigDecimal.ZERO.setScale(2);
        if (fee.signum() < 0 || fee.compareTo(MAX_FEE) > 0)
            throw new IllegalArgumentException("Enter a delivery fee from 0 to 99999.99");
        return fee.setScale(2, RoundingMode.HALF_UP);
    }

    static List<String> normalizeAreas(List<String> areas) {
        if (areas == null || areas.isEmpty()) return List.of();
        Map<String, String> unique = new LinkedHashMap<>();
        for (String value : areas) {
            if (value == null) continue;
            String area = value.strip().replaceAll("\\s+", " ");
            if (area.isEmpty()) continue;
            if (area.length() > 80) throw new IllegalArgumentException("Each delivery area can be up to 80 characters");
            unique.putIfAbsent(area.toLowerCase(Locale.ROOT), area);
        }
        if (unique.size() > 100) throw new IllegalArgumentException("Enter up to 100 delivery areas");
        return List.copyOf(unique.values());
    }

    private List<String> parse(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        try {
            List<String> areas = json.readValue(raw, AREAS);
            return areas == null ? List.of() : List.copyOf(areas);
        } catch (Exception e) {
            return List.of();
        }
    }

    private String write(List<String> areas) {
        try {
            return json.writeValueAsString(areas == null ? List.of() : areas);
        } catch (Exception e) {
            throw new IllegalStateException("Could not save delivery areas");
        }
    }

    private static BigDecimal money(BigDecimal fee) {
        return fee == null ? BigDecimal.ZERO.setScale(2) : fee.setScale(2, RoundingMode.HALF_UP);
    }
}
