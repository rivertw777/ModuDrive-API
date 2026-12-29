package com.moduDrive.common.infrastructure.messaging;

import java.util.Set;
import java.util.function.Predicate;

/** 알 수 없는 실패는 재시도 대상으로 본다 */
public final class PermanentFailures {

    // 이 모듈이 validation, DAO, Jackson에 의존하지 않도록 이름으로 비교한다

    private static final Set<String> CONVERSION = Set.of(
            "org.springframework.messaging.converter.MessageConversionException",
            "tools.jackson.core.JacksonException");

    /** DataIntegrityViolationException은 같은 메시지를 동시에 처리할 때도 나고 재시도로 풀리므로 넣지 않는다 */
    private static final Set<String> LISTENER_ONLY = Set.of(
            "jakarta.validation.ValidationException",
            "java.lang.IllegalArgumentException",
            "java.lang.NullPointerException",
            "java.lang.ClassCastException",
            "com.moduDrive.common.infrastructure.messaging.PermanentConsumeException");

    private PermanentFailures() {
    }

    public static boolean isPermanentForConsumer(Throwable failure) {
        return findCause(failure, cause -> isOneOf(cause.getClass(), CONVERSION)
                || isOneOf(cause.getClass(), LISTENER_ONLY)) != null;
    }

    /** SDK가 메시지와 무관한 문제에도 IllegalArgumentException을 던져 소비 쪽보다 좁게 판단한다 */
    public static boolean isPermanentForPublisher(Throwable failure) {
        return findCause(failure, cause -> isOneOf(cause.getClass(), CONVERSION)) != null;
    }

    public static Throwable findCause(Throwable failure, Predicate<Throwable> test) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (test.test(cause)) {
                return cause;
            }
        }
        return null;
    }

    private static boolean isOneOf(Class<?> type, Set<String> names) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (names.contains(c.getName())) {
                return true;
            }
        }
        return false;
    }
}
