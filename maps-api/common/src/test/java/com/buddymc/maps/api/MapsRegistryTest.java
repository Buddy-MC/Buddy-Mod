package com.buddymc.maps.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MapsRegistryTest {

    private static final SubjectRef MACHINE = SubjectRef.block("srv:world", "minecraft:overworld", 120, 64, -35);

    @Test
    void blockSubjectCarriesItsLocator() {
        assertEquals(SubjectKind.BLOCK, MACHINE.kind());
        assertEquals("120,64,-35", MACHINE.id());
        assertEquals("120", MACHINE.locator().get("x"));
        assertEquals("-35", MACHINE.locator().get("z"));
    }

    @Test
    void findsTheProviderThatSupportsTheSubject() {
        MapsRegistry registry = new MapsRegistry();
        registry.register(new Provider("mymod", true));

        assertEquals("mymod", registry.find(MACHINE).orElseThrow().id());
        assertTrue(registry.observe(MACHINE).ok());
    }

    @Test
    void noProviderIsAStructuredFailure() {
        MapsRegistry registry = new MapsRegistry();

        MapsObservation result = registry.observe(MACHINE);

        assertFalse(result.ok());
        assertEquals("no_provider", result.failureCode());
        assertTrue(result.message().contains("block:120,64,-35"));
    }

    @Test
    void providerFailureDoesNotEscapeTheConsumerBoundary() {
        MapsRegistry registry = new MapsRegistry();
        registry.register(new MapsProvider() {
            @Override
            public String id() {
                return "broken";
            }

            @Override
            public boolean supports(SubjectRef subject) {
                return true;
            }

            @Override
            public MapsObservation observe(SubjectRef subject) {
                throw new IllegalStateException("boom");
            }
        });

        MapsObservation result = registry.observe(MACHINE);

        assertFalse(result.ok());
        assertEquals("provider_failed", result.failureCode());
        assertTrue(result.message().contains("boom"));
    }

    @Test
    void duplicateProviderIdsAreRejected() {
        MapsRegistry registry = new MapsRegistry();
        registry.register(new Provider("mymod", true));

        assertThrows(IllegalArgumentException.class,
                () -> registry.register(new Provider("mymod", true)));
    }

    private record Provider(String id, boolean supports) implements MapsProvider {
        @Override
        public boolean supports(SubjectRef subject) {
            return supports;
        }

        @Override
        public MapsObservation observe(SubjectRef subject) {
            return MapsObservation.observed(Map.of("state", "idle"));
        }
    }
}
