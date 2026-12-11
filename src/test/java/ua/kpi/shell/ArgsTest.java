package ua.kpi.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.Test;

public class ArgsTest {
    @Test
    public void parsesValuesAndFlags() {
        Map<String, List<String>> m = Args.parse(new String[] {"--server", "--token", "T", "--port", "5050"});
        assertTrue(m.containsKey("server"));
        assertEquals("T", Args.first(m, "token"));
        assertEquals("5050", Args.first(m, "port"));
    }

    @Test
    public void repeatedKeysAreCollected() {
        Map<String, List<String>> m = Args.parse(new String[] {"--root", "a", "--root", "b"});
        assertEquals(List.of("a", "b"), Args.all(m, "root"));
    }

    @Test
    public void flagDoesNotConsumeNextArgument() {
        Map<String, List<String>> m = Args.parse(new String[] {"--tls", "--truststore", "t.p12"});
        assertTrue(m.containsKey("tls"));
        assertEquals("t.p12", Args.first(m, "truststore"));
    }

    @Test
    public void missingValueIsRejected() {
        try {
            Args.parse(new String[] {"--token"});
            org.junit.Assert.fail();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("--token"));
        }
    }

    @Test
    public void positionalArgumentIsRejected() {
        try {
            Args.parse(new String[] {"oops"});
            org.junit.Assert.fail();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("oops"));
        }
    }

    @Test
    public void defaultsAndMissingKeys() {
        Map<String, List<String>> m = Args.parse(new String[0]);
        assertNull(Args.first(m, "host"));
        assertEquals("127.0.0.1", Args.firstOr(m, "host", "127.0.0.1"));
        assertTrue(Args.all(m, "root").isEmpty());
    }

    @Test
    public void emptyArgsMeansLocalMode() {
        assertTrue(Args.parse(new String[0]).isEmpty());
    }
}
