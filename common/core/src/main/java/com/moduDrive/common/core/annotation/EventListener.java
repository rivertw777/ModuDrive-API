package com.moduDrive.common.core.annotation;

import org.springframework.core.annotation.AliasFor;
import org.springframework.stereotype.Component;

import java.lang.annotation.*;

/** Spring의 메서드용 EventListener와 달리 클래스에 붙이며, 메서드에는 {@code @SqsListener}를 따로 붙인다 */
@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Component
public @interface EventListener {

    @AliasFor(annotation = Component.class)
    String value() default "";

}