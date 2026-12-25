package net.thevpc.jeep.repo;

import java.io.IOException;

/**
 * Thrown when bytes do not form a readable class file.
 */
public class JClassFormatException extends IOException {
    public JClassFormatException(String message) {
        super(message);
    }

    public JClassFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
