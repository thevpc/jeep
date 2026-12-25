package net.thevpc.jeep.repo;

import java.util.Map;

/**
 * A snapshot of what a repository has done, for tuning and for tests.
 */
public final class JTypeRepositoryStats {
    private final long hits;
    private final long negativeHits;
    private final long loads;
    private final long bytesRead;
    private final long parseNanos;
    private final Map<String, String> failures;

    public JTypeRepositoryStats(long hits, long negativeHits, long loads, long bytesRead, long parseNanos, Map<String, String> failures) {
        this.hits = hits;
        this.negativeHits = negativeHits;
        this.loads = loads;
        this.bytesRead = bytesRead;
        this.parseNanos = parseNanos;
        this.failures = failures;
    }

    /** @return lookups answered from the cache */
    public long getHits() {
        return hits;
    }

    /** @return lookups answered by a cached absence */
    public long getNegativeHits() {
        return negativeHits;
    }

    /** @return class files read and parsed */
    public long getLoads() {
        return loads;
    }

    public long getBytesRead() {
        return bytesRead;
    }

    public long getParseNanos() {
        return parseNanos;
    }

    /** @return binary name to error message for class files that could not be read */
    public Map<String, String> getFailures() {
        return failures;
    }

    @Override
    public String toString() {
        return "hits=" + hits + " negativeHits=" + negativeHits + " loads=" + loads + " bytes=" + bytesRead
                + " parseMs=" + parseNanos / 1000000 + " failures=" + failures.size();
    }
}
