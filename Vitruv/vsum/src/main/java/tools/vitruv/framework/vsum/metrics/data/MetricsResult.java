package tools.vitruv.framework.vsum.metrics.data;

import java.time.LocalDateTime;

/**
 * Common type for the metrics results produced by the classes in
 * {@code tools.vitruv.framework.vsum.metrics.calculation} and accumulated by the buffers in
 * {@code tools.vitruv.framework.vsum.metrics.storage}.
 */
public interface MetricsResult {

    /**
     * @return when the computation for this result started
     */
    LocalDateTime calcStart();

    /**
     * @return when the computation for this result finished
     */
    LocalDateTime calcStop();
}
