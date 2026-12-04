package com.cogwork.cogworkbridge.util;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Prevents a repeated render or tick failure from flooding the log. */
public final class LogOnce {
    private static final Set<Key> REPORTED = ConcurrentHashMap.newKeySet();

    private LogOnce() { }

    public static boolean first(String operation, Object subject, Throwable failure) {
        return REPORTED.add(new Key(operation, subject, failure == null ? null : failure.getClass()));
    }

    public static boolean first(String operation, Object subject) {
        return first(operation, subject, null);
    }

    private static final class Key {
        private final String operation;
        private final Object subject;
        private final Class<?> failure;

        private Key(String operation, Object subject, Class<?> failure) {
            this.operation = operation;
            this.subject = subject;
            this.failure = failure;
        }

        public String operation() { return operation; }
        public Object subject() { return subject; }
        public Class<?> failure() { return failure; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Key)) return false;
            Key other = (Key) obj;
            return Objects.equals(operation, other.operation)
                    && Objects.equals(subject, other.subject)
                    && Objects.equals(failure, other.failure);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(operation);
            result = 31 * result + Objects.hashCode(subject);
            return 31 * result + Objects.hashCode(failure);
        }

        @Override
        public String toString() {
            return "Key[operation=" + operation + ", subject=" + subject + ", failure=" + failure + "]";
        }
    }
}
