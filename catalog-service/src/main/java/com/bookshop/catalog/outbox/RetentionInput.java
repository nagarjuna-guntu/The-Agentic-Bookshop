package com.bookshop.catalog.outbox;

import java.time.Duration;

public sealed interface RetentionInput {
    record Default() implements RetentionInput {}
    record Custom(Duration value) implements RetentionInput {}
    record Invalid(String reason) implements RetentionInput {}
}
