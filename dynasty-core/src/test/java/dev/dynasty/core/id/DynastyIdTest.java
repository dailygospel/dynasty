package dev.dynasty.core.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DynastyIdTest {
    @Test
    void parsesWithAndWithoutNamespace() {
        assertEquals(new DynastyId("dynasty", "spells/firebolt"), DynastyId.parse("spells/firebolt"));
        assertEquals(new DynastyId("mymod", "x"), DynastyId.parse("mymod:x"));
        assertEquals("dynasty:a/b", DynastyId.of("a/b").toString());
    }

    @Test
    void rejectsInvalid() {
        assertThrows(IllegalArgumentException.class, () -> DynastyId.parse("Upper:case"));
        assertThrows(IllegalArgumentException.class, () -> DynastyId.parse("a:b:c"));
        assertThrows(IllegalArgumentException.class, () -> DynastyId.parse("a:"));
        assertThrows(IllegalArgumentException.class, () -> DynastyId.of("has space"));
    }

    @Test
    void ordersByNamespaceThenPath() {
        assertEquals(-1, Integer.signum(DynastyId.parse("a:z").compareTo(DynastyId.parse("b:a"))));
        assertEquals(1, Integer.signum(DynastyId.parse("a:b").compareTo(DynastyId.parse("a:a"))));
    }
}
