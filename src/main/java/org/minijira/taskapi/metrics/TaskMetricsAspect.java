package org.minijira.taskapi.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class TaskMetricsAspect {

    private static final String METRIC_NAME = "tasks.operations";

    private final MeterRegistry meterRegistry;

    public TaskMetricsAspect(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Around("execution(public * org.minijira.taskapi.task.TaskService.*(..))")
    public Object countCall(ProceedingJoinPoint joinPoint) throws Throwable {
        String result = "failure";
        try {
            Object returnValue = joinPoint.proceed();
            result = "success";
            return returnValue;
        } finally {
            String method = joinPoint.getSignature().getName();
            meterRegistry.counter(METRIC_NAME, "method", method, "result", result).increment();
        }
    }
}
