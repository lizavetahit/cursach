package ua.kpi.shell.server.application;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.FileNode;

/** Перевіряє шаблонний метод: порядок кроків, пропуски, помилки по елементах, скасування, журнал. */
public class FileOperationTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private TestSupport env;

    @Before
    public void setUp() throws Exception {
        env = new TestSupport(tmp.newFolder("root").toPath(), tmp.newFolder("data").toPath());
    }

    /** Операція-заглушка, що записує порядок викликів. */
    private final class Probe extends FileOperation {
        final List<String> calls = new ArrayList<>();
        final int items;
        int failOn = -1;
        int skipOn = -1;
        int cancelAfter = -1;
        boolean invalid;

        Probe(int items) {
            super(TestSupport.request("Probe", List.of(), null, ConflictPolicy.SKIP, null), env.context);
            this.items = items;
        }

        @Override
        protected void validate() throws ShellException {
            calls.add("validate");
            if (invalid) {
                throw new ShellException(Commands.ERR_INVALID, "не пройшла перевірка");
            }
        }

        @Override
        protected List<PlanItem> buildPlan() {
            calls.add("buildPlan");
            List<PlanItem> plan = new ArrayList<>();
            for (int i = 0; i < items; i++) {
                plan.add(new PlanItem(new FileNode(Path.of("/probe/f" + i), 10, 0, false, false, null), null));
            }
            return plan;
        }

        @Override
        protected boolean processItem(PlanItem item) throws IOException {
            int n = Integer.parseInt(item.source().name().substring(1));
            calls.add("item" + n);
            if (n == failOn) {
                throw new IOException("збій на елементі " + n);
            }
            if (n == cancelAfter) {
                env.context.cancel();
            }
            return n != skipOn;
        }

        @Override
        protected void onCompleted() {
            calls.add("completed");
        }

        @Override
        protected String journalName() {
            return "Probe";
        }

        @Override
        protected Map<String, Object> journalDetails() {
            return Map.of("note", "тест");
        }
    }

    @Test
    public void stepsRunInTemplateOrder() throws Exception {
        Probe op = new Probe(2);
        OperationResult r = op.execute();
        assertEquals(List.of("validate", "buildPlan", "item0", "item1", "completed"), op.calls);
        assertEquals(2, r.processedCount());
        assertEquals(0, r.skippedCount());
        assertTrue(r.failures().isEmpty());
        assertFalse(r.isCancelled());
    }

    @Test
    public void validationFailureStopsBeforePlanning() {
        Probe op = new Probe(3);
        op.invalid = true;
        try {
            op.execute();
            fail("Очікувалася ShellException");
        } catch (ShellException e) {
            assertEquals(Commands.ERR_INVALID, e.code());
        }
        assertEquals(List.of("validate"), op.calls);
        assertTrue(env.repo.getJournal(10).isEmpty());
    }

    @Test
    public void skippedItemsAreCountedSeparately() throws Exception {
        Probe op = new Probe(3);
        op.skipOn = 1;
        OperationResult r = op.execute();
        assertEquals(2, r.processedCount());
        assertEquals(1, r.skippedCount());
    }

    @Test
    public void failureOnOneItemDoesNotStopTheRest() throws Exception {
        Probe op = new Probe(4);
        op.failOn = 1;
        OperationResult r = op.execute();
        assertEquals(3, r.processedCount());
        assertEquals(1, r.failures().size());
        assertTrue(r.failures().get(0)[0].endsWith("f1"));
        assertTrue(r.failures().get(0)[1].contains("збій на елементі 1"));
        assertTrue(op.calls.contains("item3"));
    }

    @Test
    public void cancellationStopsProcessingAndIsReported() throws Exception {
        Probe op = new Probe(5);
        op.cancelAfter = 1;
        OperationResult r = op.execute();
        assertTrue(r.isCancelled());
        assertTrue(op.calls.contains("item1"));
        assertFalse(op.calls.contains("item2"));
        assertTrue(op.calls.contains("completed"));
    }

    @Test
    public void progressStartsAtZeroAndEndsAtTotal() throws Exception {
        new Probe(3).execute();
        List<long[]> p = env.events.progress;
        assertTrue(p.size() >= 2);
        assertEquals(0, p.get(0)[0]);
        assertEquals(3, p.get(0)[1]);
        long[] last = p.get(p.size() - 1);
        assertEquals(3, last[0]);
        assertEquals(3, last[2]);
        assertEquals(3, last[3]);
    }

    @Test
    public void everyOperationIsWrittenToJournal() throws Exception {
        Probe op = new Probe(2);
        op.skipOn = 0;
        op.execute();
        List<Map<String, Object>> journal = env.repo.getJournal(10);
        assertEquals(1, journal.size());
        Map<String, Object> rec = journal.get(0);
        assertEquals("Probe", rec.get("command"));
        assertEquals("тест", rec.get("note"));
        assertEquals(1L, ((Number) rec.get("processed")).longValue());
        assertEquals(1L, ((Number) rec.get("skipped")).longValue());
        assertEquals(0L, ((Number) rec.get("failed")).longValue());
    }

    @Test
    public void creatorBuildsAndRunsOperationWithoutKnowingItsClass() throws Exception {
        OperationCreator creator = new OperationCreator() {
            @Override
            protected FileOperation createOperation(OperationRequest request, OperationContext context) {
                return new Probe(4);
            }
        };
        OperationResult r = creator.run(TestSupport.request("Probe", List.of(), null, ConflictPolicy.SKIP, null), env.context);
        assertEquals(4, r.processedCount());
    }
}
