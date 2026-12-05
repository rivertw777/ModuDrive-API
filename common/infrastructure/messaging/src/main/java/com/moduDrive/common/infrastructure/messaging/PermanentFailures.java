package com.moduDrive.common.infrastructure.messaging;

import java.util.Set;
import java.util.function.Predicate;

/** Tells failures retrying can fix from ones it can't. Unknown failures count as retryable. */
public final class PermanentFailures {

    // Matched by name up each class hierarchy so this module needs no validation/DAO/Jackson deps.

    private static final Set<String> CONVERSION = Set.of(
            "org.springframework.messaging.converter.MessageConversionException",
            "tools.jackson.core.JacksonException");

    /** Business code rejecting the message it was handed, consumer side only. Not {@code DataIntegrityViolationException},
     * because two copies of one message handled at once make the loser fail on {@code uk_processed_event}, and its
     * retry skips the taken claim instead of filling the DLQ. */
    private static final Set<String> LISTENER_ONLY = Set.of(
            "jakarta.validation.ValidationException", // SelfValidating command rejected the payload
            "java.lang.IllegalArgumentException",
            "java.lang.NullPointerException",
            "java.lang.ClassCastException",
            "com.moduDrive.common.infrastructure.messaging.PermanentConsumeException"); // downstream refused it

    private PermanentFailures() {
    }

    public static boolean isPermanentForConsumer(Throwable failure) {
        return findCause(failure, cause -> isOneOf(cause.getClass(), CONVERSION)
                || isOneOf(cause.getClass(), LISTENER_ONLY)) != null;
    }

    /** Narrower than the consumer side: the SDK throws {@code IllegalArgumentException} for problems
     * unrelated to the message. */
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
