package tools.vitruv.framework.vsum.metrics.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import tools.vitruv.framework.vsum.metrics.data.MetricsResult;

/**
 * Base class for the buffers in this package. Each subclass owns a single long-lived
 * calculation for one metric family, computes a {@link MetricsResult} per
 * {@link #computeMetrics(Object)} call by delegating to {@link #compute(Object)}, and
 * accumulates the results until they are retrieved and cleared via {@link #drain()}.
 *
 * @param <C> type of the input passed to {@link #computeMetrics(Object)}.
 * @param <R> type of {@link MetricsResult} produced by this buffer's metric family.
 */
public abstract class AbstractMetricsBuffer<C, R extends MetricsResult> {

    private static final Logger LOGGER = LogManager.getLogger(AbstractMetricsBuffer.class);

    private final List<R> results = new ArrayList<>();

    /**
     * Computes the metrics for one finished event and appends the result to this buffer's
     * history.
     *
     * @param input the event to compute metrics for.
     */
    public void computeMetrics(C input) {
        results.add(compute(input));
    }

    /**
     * Returns an unmodifiable snapshot of all accumulated metrics results and clears the buffer.
     *
     * @return ordered list of results since the last drain, oldest first.
     */
    public List<R> drain() {
        List<R> snapshot = Collections.unmodifiableList(new ArrayList<>(results));
        results.clear();
        LOGGER.info("Drained {} {}", snapshot.size(), resultDescription());
        return snapshot;
    }

    /**
     * Computes the metrics result for {@code input}, delegating to this buffer's underlying
     * calculation. Called once per {@link #computeMetrics(Object)}.
     */
    protected abstract R compute(C input);

    /**
     * Short description of this buffer's metric family used in the {@link #drain()} log line
     */
    protected abstract String resultDescription();
}
