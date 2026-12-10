package ua.kpi.shell.server.application;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import ua.kpi.shell.common.Commands;

public class OperationCreatorRegistryTest {
    @Test
    public void standardRegistryKnowsAllFileOperations() {
        OperationCreatorRegistry r = OperationCreatorRegistry.standard();
        assertTrue(r.contains(Commands.COPY));
        assertTrue(r.contains(Commands.MOVE));
        assertTrue(r.contains(Commands.DELETE));
        assertTrue(r.contains(Commands.SEARCH));
        assertTrue(r.resolve(Commands.COPY) instanceof CopyOperationCreator);
        assertTrue(r.resolve(Commands.MOVE) instanceof MoveOperationCreator);
        assertTrue(r.resolve(Commands.DELETE) instanceof DeleteOperationCreator);
        assertTrue(r.resolve(Commands.SEARCH) instanceof SearchOperationCreator);
    }

    @Test
    public void unknownCommandIsNotResolved() {
        OperationCreatorRegistry r = OperationCreatorRegistry.standard();
        assertFalse(r.contains("Format"));
        assertNull(r.resolve("Format"));
        assertFalse(r.contains(Commands.LIST_DIRECTORY));
    }

    @Test
    public void newOperationCanBeRegisteredWithoutChangingExistingClasses() {
        OperationCreator custom = new OperationCreator() {
            @Override
            protected FileOperation createOperation(OperationRequest request, OperationContext context) {
                return null;
            }
        };
        OperationCreatorRegistry r = new OperationCreatorRegistry().register("Archive", custom);
        assertNotNull(r.resolve("Archive"));
        assertSame(custom, r.resolve("Archive"));
        assertEquals(null, r.resolve(Commands.COPY));
    }
}
