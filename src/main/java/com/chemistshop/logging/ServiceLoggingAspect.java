package com.chemistshop.logging;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Aspect
@Component
public class ServiceLoggingAspect {

    private static final Logger LOGGER = LoggerFactory.getLogger(ServiceLoggingAspect.class);

    @Around("@within(org.springframework.stereotype.Service)")
    public Object logServiceMethod(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "." + joinPoint.getSignature().getName();
        Object result;
        long invocationStartedAt = System.nanoTime();

        try {
            result = joinPoint.proceed();
        } catch (Throwable error) {
            LOGGER.error("Service method {} failed with {} after {} ms", methodName,
                    error.getClass().getSimpleName(), elapsedMilliseconds(invocationStartedAt));
            throw error;
        }

        if (result instanceof Mono<?> mono) {
            return Mono.defer(() -> logCompletion(mono, methodName));
        }
        if (result instanceof Flux<?> flux) {
            return Flux.defer(() -> logCompletion(flux, methodName));
        }

        LOGGER.info("Service method {} completed in {} ms", methodName,
                elapsedMilliseconds(invocationStartedAt));
        return result;
    }

    private static <T> Mono<T> logCompletion(Mono<T> publisher, String methodName) {
        long startedAt = System.nanoTime();
        LOGGER.info("Service method {} started", methodName);
        return publisher
                .doOnError(error -> LOGGER.error("Service method {} failed with {}",
                        methodName, error.getClass().getSimpleName()))
                .doFinally(signal -> LOGGER.info(
                        "Service method {} finished with signal {} in {} ms",
                        methodName, signal, elapsedMilliseconds(startedAt)));
    }

    private static <T> Flux<T> logCompletion(Flux<T> publisher, String methodName) {
        long startedAt = System.nanoTime();
        LOGGER.info("Service method {} started", methodName);
        return publisher
                .doOnError(error -> LOGGER.error("Service method {} failed with {}",
                        methodName, error.getClass().getSimpleName()))
                .doFinally(signal -> LOGGER.info(
                        "Service method {} finished with signal {} in {} ms",
                        methodName, signal, elapsedMilliseconds(startedAt)));
    }

    private static long elapsedMilliseconds(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
