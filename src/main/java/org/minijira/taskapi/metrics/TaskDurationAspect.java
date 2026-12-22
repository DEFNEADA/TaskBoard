package org.minijira.taskapi.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class TaskDurationAspect {

    private static final String METRIC_NAME = "tasks.operation.duration";

    private final MeterRegistry meterRegistry;

    public TaskDurationAspect(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Around("execution(public * org.minijira.taskapi.task.TaskService.*(..))")
    public Object measureDuration(ProceedingJoinPoint joinPoint) throws Throwable {
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            return joinPoint.proceed();
        } finally {
            String method = joinPoint.getSignature().getName();
            sample.stop(meterRegistry.timer(METRIC_NAME, "method", method));
        }
    }
}
