package com.chemistshop.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.Test;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ServiceLoggingAspectTest {

    private final ServiceLoggingAspect aspect = new ServiceLoggingAspect();

    @Test
    void preservesMonoResult() throws Throwable {
        Object result = aspect.logServiceMethod(joinPoint(Mono.just("result")));

        assertThat(((Mono<?>) result).block()).isEqualTo("result");
    }

    @Test
    void preservesFluxResults() throws Throwable {
        Object result = aspect.logServiceMethod(joinPoint(Flux.just("first", "second")));

        assertThat(((Flux<?>) result).collectList().block()).isEqualTo(java.util.List.of("first", "second"));
    }

    @Test
    void preservesSynchronousResult() throws Throwable {
        Object result = aspect.logServiceMethod(joinPoint("result"));

        assertThat(result).isEqualTo("result");
    }

    private static ProceedingJoinPoint joinPoint(Object result) throws Throwable {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        Signature signature = mock(Signature.class);
        when(signature.getDeclaringType()).thenReturn(ServiceLoggingAspectTest.class);
        when(signature.getName()).thenReturn("sample");
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.proceed()).thenReturn(result);
        return joinPoint;
    }
}
