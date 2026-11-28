package tools.vitruv.dsls.vitruvocl.pipeline;

import java.nio.file.Path;
import tools.vitruv.framework.vsum.VirtualModel;
import tools.vitruv.framework.vsum.metrics.calculation.ConsistencyConstraintChecker;
import tools.vitruv.framework.vsum.metrics.calculation.ConstraintCheckSummary;

/**
 * Evaluates a VitruvOCL constraints file against a registered VSUM.
 *
 * <p>
 * Registers the given VSUM with the {@link VitruvOCL} facade on construction. Since
 * {@link VitruvOCL}'s registration is process-wide, only one {@code VsumConstraintChecker} (or
 * other {@link VitruvOCL} caller) should be active per process at a time; registering another
 * VSUM elsewhere invalidates this checker.
 */
public class VsumConstraintChecker implements ConsistencyConstraintChecker {

  private final Path constraintsFile;

  /**
   * @param vsum            the VSUM to evaluate constraints against; registered with
   *                        {@link VitruvOCL} immediately.
   * @param constraintsFile path to the {@code .ocl} file listing the constraints to evaluate.
   */
  public VsumConstraintChecker(VirtualModel vsum, Path constraintsFile) {
    VitruvOCL.registerVSUM(vsum);
    this.constraintsFile = constraintsFile;
  }

  @Override
  public ConstraintCheckSummary checkConstraints() {
    BatchValidationResult result = VitruvOCL.evaluateConstraints(constraintsFile);
    int violated = result.getViolatedConstraints().size();
    int satisfied = result.getSatisfiedConstraints().size();
    return new ConstraintCheckSummary(violated + satisfied, violated);
  }
}
