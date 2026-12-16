package uk.co.xfour.worldcraft.flags;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for country list parsing, lookup and tab completion.
 */
class CountryRegistryTest {
    private static final String JSON = "{\n  \"gb\": \"United Kingdom\",\n  \"gb-eng\": \"England\",\n"
            + "  \"ci\":\"C\u00f4te d'Ivoire\",\n  \"us\": \"United States\",\n  \"fr\" : \"France\"\n}";

    private static CountryRegistry registry() {
        CountryRegistry registry = new CountryRegistry(null, "", Duration.ZERO);
        registry.setCountries(CountryRegistry.parseCountries(JSON));
        return registry;
    }

    @Test
    void parseCountriesKeepsOnlyTwoLetterCodes() {
        Map<String, String> countries = CountryRegistry.parseCountries(JSON);
        assertEquals(List.of("gb", "ci", "us", "fr"), List.copyOf(countries.keySet()));
        assertEquals("United Kingdom", countries.get("gb"));
    }

    @Test
    void parseCountriesReturnsNothingForNonCountryDocuments() {
        assertTrue(CountryRegistry.parseCountries("<html><body>404 Not Found</body></html>").isEmpty());
        assertTrue(CountryRegistry.parseCountries("").isEmpty());
        assertTrue(CountryRegistry.parseCountries(null).isEmpty());
    }

    @Test
    void normalizeIgnoresCaseAccentsAndPunctuation() {
        assertEquals("cotedivoire", CountryRegistry.normalize("C\u00f4te d'Ivoire"));
        assertEquals("cotedivoire", CountryRegistry.normalize("  cote D IVOIRE "));
        assertEquals("unitedkingdom", CountryRegistry.normalize("United-Kingdom"));
    }

    @Test
    void findCountryMatchesCodesAndNames() {
        CountryRegistry registry = registry();
        assertEquals(Optional.of(new CountryInfo("gb", "United Kingdom")), registry.findCountry("GB"));
        assertEquals(Optional.of(new CountryInfo("gb", "United Kingdom")), registry.findCountry("united kingdom"));
        assertEquals(Optional.of(new CountryInfo("ci", "C\u00f4te d'Ivoire")), registry.findCountry("Cote dIvoire"));
        assertEquals(Optional.empty(), registry.findCountry("Atlantis"));
        assertEquals(Optional.empty(), registry.findCountry("  "));
        assertEquals(Optional.empty(), registry.findCountry(null));
    }

    @Test
    void countryNamesAreSorted() {
        assertEquals(List.of("C\u00f4te d'Ivoire", "France", "United Kingdom", "United States"),
                registry().getCountryNames());
    }

    @Test
    void copyCountriesFromSharesLoadedCountries() {
        CountryRegistry copy = new CountryRegistry(null, "", Duration.ZERO);
        assertTrue(copy.getCountryNames().isEmpty());
        copy.copyCountriesFrom(registry());
        assertTrue(copy.findCountry("fr").isPresent());
    }

    @Test
    void completionSuggestsOnlyTheArgumentBeingTyped() {
        List<String> names = registry().getCountryNames();
        assertEquals(List.of("United Kingdom", "United States"),
                CountryRegistry.completeCountryName(names, new String[] {"uni"}, 20));
        assertEquals(List.of("Kingdom"),
                CountryRegistry.completeCountryName(names, new String[] {"United", "k"}, 20));
        assertEquals(List.of("Kingdom", "States"),
                CountryRegistry.completeCountryName(names, new String[] {"united", ""}, 20));
        assertEquals(List.of("United Kingdom"),
                CountryRegistry.completeCountryName(names, new String[] {"u"}, 1));
        assertEquals(List.of(), CountryRegistry.completeCountryName(names, new String[] {"zz"}, 20));
        assertEquals(List.of(), CountryRegistry.completeCountryName(names, new String[0], 20));
    }
}
