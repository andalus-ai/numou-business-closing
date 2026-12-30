package tech.kayys.numou.businessclosing.application;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class DeadLetterOutboxWorkflowTest {
    private static final Instant NOW = Instant.parse("2026-12-30T00:00:00Z");

    @Test
    void listsOnlyAfterTenantAuthorizationAndInsideUnitOfWork() {
        AtomicReference<String> action = new AtomicReference<>();
        AtomicReference<Boolean> inTransaction = new AtomicReference<>(false);
        DeadLetterOutboxPort port = new DeadLetterOutboxPort() {
            @Override public List<DeadLetterOutboxEntry> list(String tenant, int limit, int offset) {
                assertTrue(inTransaction.get());
                assertEquals("tenant-a", tenant);
                return List.of();
            }
            @Override public boolean replay(String tenant, UUID id, String actor, String reason, Instant at) {
                fail("unexpected replay"); return false;
            }
        };
        UnitOfWork uow = new UnitOfWork() {
            @Override public <T> T execute(Supplier<T> work) {
                inTransaction.set(true);
                try { return work.get(); } finally { inTransaction.set(false); }
            }
        };
        ListDeadLetterOutboxMessages useCase = new ListDeadLetterOutboxMessages(port,
                (actor, permission, resource) -> action.set(permission), uow);
        assertTrue(useCase.handle(new ListDeadLetterOutboxMessages.Query("tenant-a", 25, 0),
                new ActorContext("tenant-a", "operator-a", "corr-a")).isEmpty());
        assertEquals("business-closing.outbox.dead-letter.read", action.get());
    }

    @Test
    void rejectsCrossTenantReplayBeforePersistence() {
        AtomicReference<Boolean> called = new AtomicReference<>(false);
        DeadLetterOutboxPort port = new DeadLetterOutboxPort() {
            @Override public List<DeadLetterOutboxEntry> list(String tenant, int limit, int offset) {
                return List.of();
            }
            @Override public boolean replay(String tenant, UUID id, String actor, String reason, Instant at) {
                called.set(true); return true;
            }
        };
        ReplayDeadLetterOutboxMessage useCase = new ReplayDeadLetterOutboxMessage(port,
                (actor, permission, resource) -> fail("authorization must not run"),
                new UnitOfWork() {
                    @Override public <T> T execute(Supplier<T> work) { return work.get(); }
                });
        var command = new ReplayDeadLetterOutboxMessage.Command("tenant-a", UUID.randomUUID(),
                "Root cause fixed", NOW);
        assertThrows(SecurityException.class, () -> useCase.handle(command,
                new ActorContext("tenant-b", "operator-b", "corr-b")));
        assertFalse(called.get());
    }

    @Test
    void authorizesAndPassesTrustedActorForReplay() {
        UUID eventId = UUID.randomUUID();
        AtomicReference<String> actorRef = new AtomicReference<>();
        AtomicReference<String> reason = new AtomicReference<>();
        DeadLetterOutboxPort port = new DeadLetterOutboxPort() {
            @Override public List<DeadLetterOutboxEntry> list(String tenant, int limit, int offset) {
                return List.of();
            }
            @Override public boolean replay(String tenant, UUID id, String actor, String why, Instant at) {
                assertEquals("tenant-a", tenant);
                assertEquals(eventId, id);
                assertEquals(NOW, at);
                actorRef.set(actor); reason.set(why); return true;
            }
        };
        AtomicReference<String> permission = new AtomicReference<>();
        ReplayDeadLetterOutboxMessage useCase = new ReplayDeadLetterOutboxMessage(port,
                (actor, action, resource) -> permission.set(action),
                new UnitOfWork() {
                    @Override public <T> T execute(Supplier<T> work) { return work.get(); }
                });
        assertTrue(useCase.handle(new ReplayDeadLetterOutboxMessage.Command(
                "tenant-a", eventId, "Root cause fixed", NOW),
                new ActorContext("tenant-a", "operator-a", "corr-a")));
        assertEquals("business-closing.outbox.dead-letter.replay", permission.get());
        assertEquals("operator-a", actorRef.get());
        assertEquals("Root cause fixed", reason.get());
    }
}
