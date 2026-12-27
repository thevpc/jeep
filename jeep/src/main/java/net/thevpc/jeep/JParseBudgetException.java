package net.thevpc.jeep;

/**
 * Thrown when a parse tries more alternatives than a source can reasonably need. A backtracking parser meeting an unclosed
 * parenthesis ahead of call-heavy code retries the same constructs exponentially often; failing early with a clear message beats
 * a compiler that appears to hang.
 */
public class JParseBudgetException extends RuntimeException {
    public JParseBudgetException(String message) {
        super(message);
    }
}
