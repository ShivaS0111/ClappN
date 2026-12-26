package biz.craftline.server.feature.businessstore.domain.model;

import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public final class StoreCurrency {
    private StoreCurrency() {}
    public record Country(String code, String name, String currencyCode) {}
    private static final Map<String, Country> COUNTRIES = new TreeMap<>();
    static {
        Arrays.stream(Locale.getISOCountries()).forEach(code -> {
            Locale location = new Locale.Builder().setRegion(code).build();
            Currency currency = Currency.getInstance(location);
            // The checkout, cash and gateway contracts all use hundredths.
            if (currency != null && currency.getDefaultFractionDigits() == 2) {
                COUNTRIES.put(code, new Country(code, location.getDisplayCountry(Locale.ENGLISH), currency.getCurrencyCode()));
            }
        });
    }

    public static List<Country> options() {
        return COUNTRIES.values().stream().sorted(java.util.Comparator.comparing(Country::name)).toList();
    }

    public static String code(String countryCode) {
        if (countryCode == null) return "INR";
        Country country = COUNTRIES.get(countryCode);
        if (country == null) throw new IllegalArgumentException("Choose a supported store country");
        return country.currencyCode();
    }
}
