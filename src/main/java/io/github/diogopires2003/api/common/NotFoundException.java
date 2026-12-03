package io.github.diogopires2003.api.common;

public class NotFoundException extends RuntimeException {

    public NotFoundException() {
        super("NOT_FOUND");
    }
}
