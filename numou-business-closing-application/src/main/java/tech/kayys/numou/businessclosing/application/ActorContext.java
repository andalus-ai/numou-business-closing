package tech.kayys.numou.businessclosing.application;

/** Must be constructed by a trusted authentication/tenant boundary, never from request fields. */
public record ActorContext(String tenantId, String actorReference, String correlationId) {
    public ActorContext {
        if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("tenantId required");
        if (actorReference == null || actorReference.isBlank()) throw new IllegalArgumentException("actorReference required");
        if (correlationId == null || correlationId.isBlank()) throw new IllegalArgumentException("correlationId required");
    }
}
