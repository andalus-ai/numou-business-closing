package tech.kayys.numou.businessclosing.application;

import java.util.function.Supplier;

public interface UnitOfWork {
    <T> T execute(Supplier<T> work);
}
