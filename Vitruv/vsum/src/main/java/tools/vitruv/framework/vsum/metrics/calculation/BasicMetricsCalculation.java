package tools.vitruv.framework.vsum.metrics.calculation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import tools.vitruv.change.atomic.EChange;
import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.change.composite.description.VitruviusChange;
import tools.vitruv.framework.views.ViewSource;
import tools.vitruv.framework.vsum.branch.storage.EChangeToEntryConverter;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeBuffer;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeEntry;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeType;
import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;

/**
 * Computes basic propagation metrics (file change size, element change size,
 * element change operation count, model change size, change type counts,
 * propagation time) and returns them as a {@link BasicMetricsResult}.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.storage.BasicMetricsBuffer}.
 */
public class BasicMetricsCalculation {

  private static final Logger LOGGER = LogManager.getLogger(BasicMetricsCalculation.class);


  private final ViewSource viewSource;
  private final EChangeToEntryConverter eChangeConverter;
  private final SemanticChangeBuffer semanticChangeBuffer;

  private static final Path CHANGED_FILES_REPORT = Paths.get("changed-files-report.txt");
  
  private int modelSizeBeforeCP;
  private LocalDateTime CPStart;

  private Set<EChange<EObject>> elementChanges = new HashSet<>(); 

  /**
   * @param viewSource           source of the models observed before/after propagation, used to
   *                             compute {@code modelChangeSize}.
   * @param eChangeConverter     resolves raw {@code EChange}s to the semantic entries used for
   *                             element-size and change-type-count calculations.
   * @param semanticChangeBuffer resolves the resource URIs used for file-change-size calculation.
   */
  public BasicMetricsCalculation(ViewSource viewSource, EChangeToEntryConverter eChangeConverter,
      SemanticChangeBuffer semanticChangeBuffer) {
    this.viewSource = viewSource;
    this.eChangeConverter = eChangeConverter;
    this.semanticChangeBuffer = semanticChangeBuffer;
  }

  /**
   * Captures the before-propagation snapshot (view-source model count and URIs, start time)
   * that {@link #computeMetrics(Iterable)} diffs against once the propagation finishes.
   */
  public void onChangePropagationStart() {
    Collection<Resource> modelsBeforeCP = viewSource.getViewSourceModels();
    modelSizeBeforeCP = modelsBeforeCP.size();
    CPStart = LocalDateTime.now();
  }

  /**
   * Computes all basic metrics for one finished propagation, against the snapshot captured by
   * the preceding {@link #onChangePropagationStart()} call, and returns them as a new
   * {@link BasicMetricsResult}.
   *
   * @param propagatedChanges the changes produced by the propagation.
   */
  public BasicMetricsResult computeMetrics(Iterable<PropagatedChange> propagatedChanges) {
    LocalDateTime cpStop = LocalDateTime.now();

    LOGGER.debug("Computing basic metrics");

    Set<String> changedFileUris = computeFileChangeSize(propagatedChanges);
    int fileChangeSize = changedFileUris.size();
    int elementChangeOperationCount = computeElementChangeOperationCount(propagatedChanges);
    // Both ECS and CTC are derived from the same converted entries => resolved once here 
    List<SemanticChangeEntry> semanticChangeEntries =
        eChangeConverter.convert(new ArrayList<>(elementChanges));
    int elementChangesize = computeElementChangeSize(semanticChangeEntries);
    int modelSizeAfter = computeModelSizeAfter();
    int modelSizeBefore;

    if (CPStart != null) {
      modelSizeBefore = modelSizeBeforeCP;
    } else {
      LOGGER.warn("computeMetrics() called without a preceding onChangePropagationStart(); "
          + "falling back to modelSizeBefore=modelSizeAfter={}", modelSizeAfter);
      modelSizeBefore = modelSizeAfter;
    }
    Map<SemanticChangeType, Integer> changeTypeCount = computeChangeTypeCount(semanticChangeEntries);
    
    // --- Change Propagation Time ---
    Duration duration = CPStart != null ? Duration.between(CPStart, cpStop) : Duration.ZERO;
    long propagationMinutes = duration.toMinutes();
    long propagationSeconds = duration.toSeconds() % 60;
    long propagationMilliseconds = duration.toMillis() % 1000;

    LocalDateTime calcStop = LocalDateTime.now();

    writeChangedFilesReport(changedFileUris);

    return new BasicMetricsResult(
      cpStop, calcStop, fileChangeSize, elementChangesize, elementChangeOperationCount,
      modelSizeBefore, modelSizeAfter,
      propagationMinutes, propagationSeconds, propagationMilliseconds, duration, changeTypeCount);
  }

  // ---- File Change Size ----
  private Set<String> computeFileChangeSize(Iterable<PropagatedChange> propagatedChanges) {
    Set<String> uris = new HashSet<>();
    for (PropagatedChange pc : propagatedChanges) {
      VitruviusChange<EObject> original = pc.getOriginalChange();
      VitruviusChange<EObject> consequential = pc.getConsequentialChanges();

      if (original != null) {
        for (EChange<EObject> e : original.getEChanges()) {
          uris.add(semanticChangeBuffer.resolveResourceUri(e));
        }
      }
      if (consequential != null) {
        for (EChange<EObject> e : consequential.getEChanges()) {
          uris.add(semanticChangeBuffer.resolveResourceUri(e));
        }
      }
    }

    LOGGER.debug("fileChangeSize={}", uris.size());
    return uris;
  }

  private void writeChangedFilesReport(Set<String> uris) {
    if (uris.isEmpty())
      return;
    StringBuilder sb = new StringBuilder();
    sb.append("[").append(LocalDateTime.now()).append("] Changed files (").append(uris.size()).append("):\n");
    for (String uri : uris) {
      sb.append("  - ").append(uri).append("\n");
    }
    sb.append("\n");
    try {
      Files.writeString(CHANGED_FILES_REPORT, sb.toString(),
          StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    } catch (IOException e) {
      LOGGER.warn("Could not write changed-files report: {}", e.getMessage());
    }
  }

  // ---- Element Change Operations Count ----
  private int computeElementChangeOperationCount(Iterable<PropagatedChange> propagatedChanges) {
    Set<EChange<EObject>> changes = new HashSet<>();
    for (PropagatedChange pc : propagatedChanges) {
      VitruviusChange<EObject> original = pc.getOriginalChange();
      VitruviusChange<EObject> consequential = pc.getConsequentialChanges();

      if (original != null) {
        for (EChange<EObject> e : original.getEChanges()) {
          changes.add(e);
        }
      }
      if (consequential != null) {
        for (EChange<EObject> e : consequential.getEChanges()) {
          changes.add(e);
        }
      }
    }

    elementChanges = changes; 
    int elementOperationCount = changes.size();
    LOGGER.debug("elementChangeOperationCount={}", elementOperationCount);
    return elementOperationCount;
  }


  // ---- Element Change Size ----
  private int computeElementChangeSize(List<SemanticChangeEntry> entries) {
    Set<String> changedElements = new HashSet<>();
    for (SemanticChangeEntry entry : entries) {
      changedElements.add(entry.getElementUuid());
    }

    return changedElements.size();
  }


  //---- Model Change Size ----
  private int computeModelSizeAfter() {
    Collection<Resource> modelsAfterCP = viewSource.getViewSourceModels();
    int modelSizeAfterCP = modelsAfterCP.size();

    LOGGER.debug("modelChangeSize={}", modelSizeAfterCP - modelSizeBeforeCP);
    return modelSizeAfterCP;
  }

  // ---- Change Type Count ----
  private Map<SemanticChangeType, Integer> computeChangeTypeCount(
      List<SemanticChangeEntry> semanticChanges) {
    Map<SemanticChangeType, List<SemanticChangeEntry>> changesPerType = semanticChanges.stream()
        .collect(Collectors.groupingBy(SemanticChangeEntry::getChangeType));

    Map<SemanticChangeType, Integer> counts = new HashMap<>();
    StringBuilder sb = new StringBuilder("Change Type Count:\n");
    for (Map.Entry<SemanticChangeType, List<SemanticChangeEntry>> entry : changesPerType.entrySet()) {
      int typeCount = entry.getValue().size();
      counts.put(entry.getKey(), typeCount);
      sb.append(entry.getKey().getDescription()).append(" ").append(typeCount).append(" times.\n");
    }
    LOGGER.debug(sb.toString());
    return counts;
  }

}
