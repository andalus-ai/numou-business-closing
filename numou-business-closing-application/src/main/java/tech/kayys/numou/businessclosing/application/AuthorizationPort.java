package tech.kayys.numou.businessclosing.application;

public interface AuthorizationPort {
    void require(ActorContext actor, String action, String resourceReference);
}
