package ua.kpi.shell.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class JsonTest {
    @Test
    public void writesAndParsesNestedStructure() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", 42L);
        m.put("ok", true);
        m.put("nothing", null);
        m.put("list", List.of("a", 1L, false));
        m.put("inner", Map.of("k", "v"));
        Map<String, Object> back = Json.parseObject(Json.write(m));
        assertEquals(42L, ((Number) back.get("id")).longValue());
        assertEquals(Boolean.TRUE, back.get("ok"));
        assertNull(back.get("nothing"));
        assertEquals(3, ((List<?>) back.get("list")).size());
        assertEquals("v", ((Map<?, ?>) back.get("inner")).get("k"));
    }

    @Test
    public void escapesSpecialAndUnicodeCharacters() {
        String text = "рядок \"з лапками\"\n\tі \\ слешем, емодзі 😀";
        Object back = Json.parse(Json.write(text));
        assertEquals(text, back);
    }

    @Test
    public void parsesNumbersOfDifferentKinds() {
        List<?> l = (List<?>) Json.parse("[0, -5, 12345678901, 1.5, 2e3]");
        assertEquals(0L, ((Number) l.get(0)).longValue());
        assertEquals(-5L, ((Number) l.get(1)).longValue());
        assertEquals(12345678901L, ((Number) l.get(2)).longValue());
        assertEquals(1.5, ((Number) l.get(3)).doubleValue(), 1e-9);
        assertEquals(2000.0, ((Number) l.get(4)).doubleValue(), 1e-9);
    }

    @Test
    public void decodesUnicodeEscapes() {
        assertEquals("Я", Json.parse("\"\\u042F\""));
    }

    @Test
    public void rejectsInvalidDocuments() {
        String[] bad = {"{", "[1,", "{\"a\":}", "tru", "\"abc", "{\"a\":1} x", "", "[1 2]"};
        for (String s : bad) {
            try {
                Json.parse(s);
                throw new AssertionError("Очікувалася помилка для: " + s);
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage() != null);
            }
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void parseObjectRequiresObject() {
        Json.parseObject("[1,2]");
    }

    @Test
    public void roundTripsLargeList() {
        List<Object> big = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            big.add(Map.of("n", (long) i, "s", "елемент " + i));
        }
        List<?> back = (List<?>) Json.parse(Json.write(big));
        assertEquals(5000, back.size());
        assertEquals("елемент 4999", ((Map<?, ?>) back.get(4999)).get("s"));
    }
}
