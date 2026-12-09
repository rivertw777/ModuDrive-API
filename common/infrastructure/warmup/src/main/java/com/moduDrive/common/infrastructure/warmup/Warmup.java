package com.moduDrive.common.infrastructure.warmup;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a {@link WarmupRunner}, which {@code modudrive.warmup.enabled=false} turns off to compare cold starts. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
public @interface Warmup {
}
