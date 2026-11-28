package tools.vitruv.methodologisttemplate.vsum;

import brakesystem.*;
import mir.reactions.brakesystem2cad.Brakesystem2cadChangePropagationSpecification;
import mir.reactions.cad2brakesystem.Cad2brakesystemChangePropagationSpecification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.vitruv.framework.vsum.branch.BranchManager;
import tools.vitruv.framework.vsum.branch.MergeManager;
import tools.vitruv.framework.vsum.branch.data.ModelMergeResult;
import tools.vitruv.framework.vsum.branch.handler.PostCheckoutHandler;
import tools.vitruv.framework.vsum.branch.merge.SemanticMergeEngine;
import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.ConsistencyOutcomeMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.MergeAttemptMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.MergeConflictMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.PropagationBehaviourMetricsResult;

import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end case study integration tests covering the seven thesis scenarios S1-S7.
 *
 * <p>Uses the real vehicle braking system metamodel (Brakesystem, BrakeDisk, ABSSensor,
 * BrakeCaliper) with bidirectional consistency rules between M1 (brakesystem) and M2 (CAD_Model).
 * Shared VSUM/git fixture setup, model-manipulation helpers, consistency checking, and
 * metrics-draining helpers live in {@link AbstractBrakeCaseStudyTest}.
 */
@DisplayName("Case study (brake system): S1-S7 developer scenarios")
class BrakeCaseStudyIntegrationTest extends AbstractBrakeCaseStudyTest {

    /**
     * S1: A single numeric attribute is modified on the existing BrakeDisk instance.
     * disk1.diameterInMM changes from 320.0 to 350.0. One CPR fires and propagates
     * the new value to the corresponding NumericParameter in the CAD model.
     */
    @Test
    @DisplayName("S1: single numeric attribute update propagates to CAD model")
    void s1SingleNumericAttributeUpdate() throws Exception {
        changeDiameter("disk1", 350.0f);
        commitAndWaitForChangelog("S1: change disk1.diameterInMM 320 -> 350", BRANCH_MAIN);

        // M1: attribute updated.
        assertEquals(350.0f, getDisk("disk1").getDiameterInMM(), 0.001f,
                "S1: disk1.diameterInMM must be 350.0 after change");

        // M2: CPR propagated the new value to CAD.
        assertEquals(350.0f, getNumericParamValue("disk1", "Diameter"), 0.001f,
                "S1: CAD Diameter for disk1 must be 350.0 after CPR propagation");

        BasicMetricsResult metrics = drainBasicMetricsForLastCommit("S1");
        assertTrue(metrics.elementChangeSize() == 2,
                "S1: metrics must report two changed elements");
        assertTrue(metrics.elementChangeOperationCount() == 2,
                "S1: metrics must report two elements change operations");
        assertTrue(metrics.fileChangeSize() == 2,
                "S1: metrics must report two changed files (brakesystem.model and example.cad)");

        ConsistencyOutcomeMetricsResult consistencyMetrics = drainConsistencyMetricsForLastCommit("S1");
        assertEquals(0, consistencyMetrics.consistencyViolationCount(),
                "S1: no consistency constraints should be violated after CPR propagation");
        assertEquals(1.0f, consistencyMetrics.consistencyPreservationScope(), 0.001f,
                "S1: consistency preservation scope must be 1.0 after CPR propagation");

        PropagationBehaviourMetricsResult propMetrics = drainPropagationBehaviourMetricsForLastCommit("S1");
        assertEquals(2, propMetrics.executedCPRCount(),
                "S1: two CPRs must have executed (forward propagation plus the no-op reverse guard)");
        assertEquals(0.5f, propMetrics.impactScope(), 0.001f,
                "S1: half of all changes are consequential (1 original, 1 consequential)");

        printPropagationOverhead("S1", metrics, propMetrics, consistencyMetrics);
    }

    /**
     * S2: Four attributes across two brake components change simultaneously in one commit:
     * disk1.diameterInMM 320->350, disk1.brakeDiskThicknessInMM 28->32,
     * disk1.ventilated true->false, caliper1.type "floating"->"fixed".
     * All four CPRs fire in a single propagation round.
     */
    @Test
    @DisplayName("S2: simultaneous multi-attribute update across multiple parameter types")
    void s2MultiAttributeUpdate() throws Exception {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            BrakeDisk disk = bs.getBrakeComponents().stream()
                    .filter(c -> "disk1".equals(c.getId()) && c instanceof BrakeDisk)
                    .map(c -> (BrakeDisk) c).findFirst()
                    .orElseThrow(() -> new AssertionError("disk1 not found"));
            disk.setDiameterInMM(350.0f);
            disk.setBrakeDiskThicknessInMM(32.0f);
            disk.setVentilated(false);

            BrakeCaliper caliper = bs.getBrakeComponents().stream()
                    .filter(c -> "caliper1".equals(c.getId()) && c instanceof BrakeCaliper)
                    .map(c -> (BrakeCaliper) c).findFirst()
                    .orElseThrow(() -> new AssertionError("caliper1 not found"));
            caliper.setType("fixed");
        });
        commitAndWaitForChangelog("S2: simultaneous multi-attribute update on disk1 and caliper1", BRANCH_MAIN);

        // M1: all four attribute changes must be reflected.
        BrakeDisk disk = getDisk("disk1");
        assertEquals(350.0f, disk.getDiameterInMM(), 0.001f,
                "S2: disk1.diameterInMM must be 350.0");
        assertEquals(32.0f, disk.getBrakeDiskThicknessInMM(), 0.001f,
                "S2: disk1.brakeDiskThicknessInMM must be 32.0");
        assertFalse(disk.isVentilated(),
                "S2: disk1.ventilated must be false");
        assertEquals("fixed", getCaliper("caliper1").getType(),
                "S2: caliper1.type must be \"fixed\"");

        // M2: NumericParameters propagated (parameter names confirmed by test baseline).
        assertEquals(350.0f, getNumericParamValue("disk1", "Diameter"), 0.001f,
                "S2: CAD Diameter for disk1 must be 350.0");
        assertEquals(32.0f, getNumericParamValue("disk1", "Brake Disk Thickness"), 0.001f,
                "S2: CAD Brake Disk Thickness for disk1 must be 32.0");
        assertFalse(getBooleanParamValue("disk1", "Ventilated"),
                "S2: CAD Ventilated for disk1 must be false");

        BasicMetricsResult metrics = drainBasicMetricsForLastCommit("S2");
        assertTrue(metrics.elementChangeSize() >= 4,
                "S2: metrics must report at least the 4 changed attributes plus propagated CAD changes");

        ConsistencyOutcomeMetricsResult consistencyMetrics = drainConsistencyMetricsForLastCommit("S2");
        assertEquals(0, consistencyMetrics.consistencyViolationCount(),
                "S2: no consistency constraints should be violated after CPR propagation");
        assertEquals(1.0f, consistencyMetrics.consistencyPreservationScope(), 0.001f,
                "S2: consistency preservation scope must be 1.0 after CPR propagation");

        PropagationBehaviourMetricsResult propMetrics = drainPropagationBehaviourMetricsForLastCommit("S2");
        assertEquals(6, propMetrics.executedCPRCount(),
                "S2: six CPRs must have executed (4 forward propagations plus 2 no-op reverse guards for the 2 numeric attributes)");
        assertEquals(0.5f, propMetrics.impactScope(), 0.001f,
                "S2: half of all changes are consequential (4 original, 4 consequential)");

        printPropagationOverhead("S2", metrics, propMetrics, consistencyMetrics);
    }


    /**
     * S3: Two independent propagations. Propagation A adds a new BrakeDisk (disk2,
     * diameterInMM=300, thickness=25, ventilated=true); CPRs create a CAD Namespace and
     * Parameters. Propagation B deletes disk2; the CPRs remove the CAD elements.
     */
    @Test
    @DisplayName("S3: element addition followed by deletion keeps M1 and CAD consistent")
    void s3StructuralAdditionAndDeletion() throws Exception {
        //1.step: Add disk2 to the BrakeSystem.
        addDisk("disk2", 300.0f, 25.0f, true);
        commitAndWaitForChangelog("S3a: add disk2 (300mm, 28mm, ventilated)", BRANCH_MAIN);

        assertTrue(getDiskPresent("disk2"),
                "S3a: disk2 must be present in M1 after addition");
        assertTrue(getCadNamespacePresent("disk2"),
                "S3a: CAD namespace for disk2 must exist after addition");
        assertEquals(300.0f, getNumericParamValue("disk2", "Diameter"), 0.001f,
                "S3a: CAD Diameter for disk2 must be 300.0 after CPR propagation");

        BasicMetricsResult additionMetrics = drainBasicMetricsForLastCommit("S3a");
        assertTrue(additionMetrics.elementChangeSize() > 0,
                "S3a: metrics must report the structural addition and its propagated CAD elements");

        ConsistencyOutcomeMetricsResult additionConsistencyMetrics = drainConsistencyMetricsForLastCommit("S3a");
        assertEquals(0, additionConsistencyMetrics.consistencyViolationCount(),
                "S3a: no consistency constraints should be violated after adding disk2");
        assertEquals(1.0f, additionConsistencyMetrics.consistencyPreservationScope(), 0.001f,
                "S3a: consistency preservation scope must be 1.0 after adding disk2");

        PropagationBehaviourMetricsResult additionPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S3a");
        printPropagationOverhead("S3a", additionMetrics, additionPropMetrics, additionConsistencyMetrics);

        //2.step: Delete disk2 from the BrakeSystem.
        removeDisk("disk2");
        commitAndWaitForChangelog("S3d: remove disk2", BRANCH_MAIN);

        assertFalse(getDiskPresent("disk2"),
                "S3d: disk2 must not be present in M1 after deletion");
        assertFalse(getCadNamespacePresent("disk2"),
                "S3d: CAD namespace for disk2 must be removed after deletion");

        BasicMetricsResult deletionMetrics = drainBasicMetricsForLastCommit("S3d");
        assertTrue(deletionMetrics.elementChangeSize() > 0,
                "S3d: metrics must report the structural deletion and its propagated CAD removals");

        ConsistencyOutcomeMetricsResult deletionConsistencyMetrics = drainConsistencyMetricsForLastCommit("S3d");
        assertEquals(0, deletionConsistencyMetrics.consistencyViolationCount(),
                "S3d: no consistency constraints should be violated after removing disk2");
        assertEquals(1.0f, deletionConsistencyMetrics.consistencyPreservationScope(), 0.001f,
                "S3d: consistency preservation scope must be 1.0 after removing disk2");

        PropagationBehaviourMetricsResult deletionPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S3d");
        printPropagationOverhead("S3d", deletionMetrics, deletionPropMetrics, deletionConsistencyMetrics);
    }

    /**
     * S4: Demonstrates that the consistency outcome metric detects real inconsistency.
     * Starting from the consistent baseline established in {@link AbstractBrakeCaseStudyTest#setUp},
     * {@code example.cad} is edited directly on disk via a standalone {@link org.eclipse.emf.ecore.resource.ResourceSet},
     * bypassing Vitruvius and its CPRs entirely -- as an external CAD tool might. Reloading the
     * V-SUM picks up the drifted value without any CPR re-firing, so
     * {@link AbstractBrakeCaseStudyTest#checkBrakeSystemConsistency} (invoked directly here, since a plain
     * reload never triggers {@code finishedChangePropagation}) reports exactly one violated
     * constraint out of the ten checked across disk1, sensor1 and caliper1.
     */
    @Test
    @DisplayName("S4: consistency outcome metrics detect an externally introduced M1/CAD drift")
    void s4ConsistencyMetricsDetectExternalDrift() throws Exception {
        corruptCadDiameterOnDisk("disk1", 999.0f);
        vsum.reload();

        // A plain reload never fires finishedChangePropagation, so drive the buffer directly.
        consOutcomMetricsBuffer.computeMetrics(List.of());
        ConsistencyOutcomeMetricsResult metrics =
                drainConsistencyMetricsForLastCommit("S4");

        assertEquals(1, metrics.consistencyViolationCount(),
                "exactly one constraint (disk1's CAD Diameter) should be violated after the drift");
        assertEquals(0.9f, metrics.consistencyPreservationScope(), 0.001f,
                "9 of the 10 checked constraints (disk1: 4, sensor1: 3, caliper1: 3) remain valid");

        // M1 was never touched -- only the CAD file was corrupted on disk.
        assertEquals(320.0f, getDisk("disk1").getDiameterInMM(), 0.001f,
                "disk1.diameterInMM in M1 must be unaffected by the external CAD-side drift");
    }


    /**
     * S5: Two branches diverge from the initial state and make non-overlapping changes.
     * Branch A: disk1.diameterInMM 320->350. Branch B: sensor1.lengthInMM 42.5->45.0.
     * Both merges into main succeed with no conflicts.
     */
    @Test
    @DisplayName("S5: conflict-free parallel branch merge succeeds cleanly")
    void s5ConflictFreeMerge() throws Exception {
        BranchManager branchMgr = new BranchManager(tempDir);
        branchMgr.setPostCheckoutHandler(new PostCheckoutHandler(vsum));

        //1.step: Branch A changes disk1.diameterInMM from 320.0 to 350.0.
        branchMgr.createBranch("branch-a", BRANCH_MAIN);
        branchMgr.switchBranch("branch-a");
        changeDiameter("disk1", 350.0f);
        commitAndWaitForChangelog("branch-a: change disk1.diameterInMM to 350", "branch-a");
        BasicMetricsResult branchABasicMetrics = drainBasicMetricsForLastCommit("S5 branch-a");
        ConsistencyOutcomeMetricsResult branchAConsistencyMetrics = drainConsistencyMetricsForLastCommit("S5 branch-a");
        PropagationBehaviourMetricsResult branchAPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S5 branch-a");
        printPropagationOverhead("S5 branch-a", branchABasicMetrics, branchAPropMetrics, branchAConsistencyMetrics);

        //2.step: Branch B changes sensor1.lengthInMM from 42.5 to 45.0.
        branchMgr.switchBranch(BRANCH_MAIN);
        branchMgr.createBranch("branch-b", BRANCH_MAIN);
        branchMgr.switchBranch("branch-b");
        changeSensorLength("sensor1", 45.0f);
        commitAndWaitForChangelog("branch-b: change sensor1.lengthInMM to 45", "branch-b");
        BasicMetricsResult branchBBasicMetrics = drainBasicMetricsForLastCommit("S5 branch-b");
        ConsistencyOutcomeMetricsResult branchBConsistencyMetrics = drainConsistencyMetricsForLastCommit("S5 branch-b");
        PropagationBehaviourMetricsResult branchBPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S5 branch-b");
        printPropagationOverhead("S5 branch-b", branchBBasicMetrics, branchBPropMetrics, branchBConsistencyMetrics);

        //3.step: Merge both branches into main sequentially; neither should conflict.
        branchMgr.switchBranch(BRANCH_MAIN);
        MergeManager mm = new MergeManager(tempDir);
        mm.suppressTriggerFile();
        mm.setPostMergeReload(() -> vsum.reload());
        mm.addMergeListener(metricsListener);
        mm.setMergeEngine(new SemanticMergeEngine(tempDir,
                List.of(new Brakesystem2cadChangePropagationSpecification(),
                        new Cad2brakesystemChangePropagationSpecification()),
                createNonInteractiveProvider()));

        ModelMergeResult resultA = mm.merge("branch-a");
        assertEquals(ModelMergeResult.MergeStatus.SUCCESS, resultA.getStatus(),
                "S5: merge of branch-a must succeed");
        assertTrue(resultA.getConflictingFiles().isEmpty(),
                "S5: branch-a merge must report no conflicting files");

        mm.setMergeEngine(new SemanticMergeEngine(tempDir,
                List.of(new Brakesystem2cadChangePropagationSpecification(),
                        new Cad2brakesystemChangePropagationSpecification()),
                createNonInteractiveProvider()));
        ModelMergeResult resultB = mm.merge("branch-b");
        assertEquals(ModelMergeResult.MergeStatus.SUCCESS, resultB.getStatus(),
                "S5: merge of branch-b must succeed, changes are non-overlapping");
        assertTrue(resultB.getConflictingFiles().isEmpty(),
                "S5: branch-b merge must report no conflicting files");

        List<MergeAttemptMetricsResult> mergeMetrics = mergeAttemptMetricsBuffer.drain();
        System.out.println("S5 merge metrics: " + mergeMetrics);
        assertEquals(1.0f, mergeMetrics.get(mergeMetrics.size() - 1).branchesMergeSuccessRate(), 0.001f,
                "S5: both merges succeeded, so the branch merge success rate must be 1.0");
        List<MergeConflictMetricsResult> propagationMetrics = mergeConflictMetricsBuffer.drain();
        System.out.println("S5 propagation metrics: " + propagationMetrics);

        //4.step: Verify both changes are present in M1 after all merges.
        assertEquals(350.0f, getDisk("disk1").getDiameterInMM(), 0.001f,
                "S5: disk1.diameterInMM must be 350.0 (from branch-a) after both merges");
        assertEquals(45.0f, getSensor("sensor1").getLengthInMM(), 0.001f,
                "S5: sensor1.lengthInMM must be 45.0 (from branch-b) after both merges");

        // M2: CAD Diameter must reflect branch-a's propagated change.
        assertEquals(350.0f, getNumericParamValue("disk1", "Diameter"), 0.001f,
                "S5: CAD Diameter for disk1 must be 350.0 after merges");
    }


    /**
     * S6: Two branches both modify disk1.diameterInMM from 320.0 (branch A to 350.0,
     * branch B to 330.0), creating a semantic conflict. Branch B additionally changes
     * caliper1.type from "floating" to "fixed" — a non-conflicting change.
     * After branch A merges cleanly, the merge of branch B is blocked; the conflict
     * descriptor identifies diameterInMM as the conflicting feature while caliper1.type
     * is absent from the conflict report.
     */
    @Test
    @DisplayName("S6: conflicting merge is blocked; non-conflicting caliper change is correctly identified")
    void s6ConflictingMerge() throws Exception {
        BranchManager branchMgr = new BranchManager(tempDir);
        branchMgr.setPostCheckoutHandler(new PostCheckoutHandler(vsum));

        //1.step: Branch A changes disk1.diameterInMM from 320.0 to 350.0.
        branchMgr.createBranch("branch-a", BRANCH_MAIN);
        branchMgr.switchBranch("branch-a");
        changeDiameter("disk1", 350.0f);
        commitAndWaitForChangelog("branch-a: change diameterInMM to 350", "branch-a");
        BasicMetricsResult branchABasicMetrics = drainBasicMetricsForLastCommit("S6 branch-a");
        ConsistencyOutcomeMetricsResult branchAConsistencyMetrics = drainConsistencyMetricsForLastCommit("S6 branch-a");
        PropagationBehaviourMetricsResult branchAPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S6 branch-a");
        printPropagationOverhead("S6 branch-a", branchABasicMetrics, branchAPropMetrics, branchAConsistencyMetrics);

        //2.step: Branch B changes disk1.diameterInMM to 330.0 AND caliper1.type to "fixed".
        branchMgr.switchBranch(BRANCH_MAIN);
        branchMgr.createBranch("branch-b", BRANCH_MAIN);
        branchMgr.switchBranch("branch-b");
        changeDiameter("disk1", 330.0f);
        changeCaliperType("caliper1", "fixed");
        commitAndWaitForChangelog("branch-b: change diameterInMM to 330 and type to fixed", "branch-b");
        BasicMetricsResult branchBBasicMetrics = drainBasicMetricsForLastCommit("S6 branch-b");
        ConsistencyOutcomeMetricsResult branchBConsistencyMetrics = drainConsistencyMetricsForLastCommit("S6 branch-b");
        PropagationBehaviourMetricsResult branchBPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S6 branch-b");
        printPropagationOverhead("S6 branch-b", branchBBasicMetrics, branchBPropMetrics, branchBConsistencyMetrics);

        //3.step: Merge branch-a into main (no conflict; only branch-a modified diameterInMM so far).
        branchMgr.switchBranch(BRANCH_MAIN);
        MergeManager mmA = new MergeManager(tempDir);
        mmA.suppressTriggerFile();
        mmA.setPostMergeReload(() -> vsum.reload());
        mmA.addMergeListener(metricsListener);
        mmA.setMergeEngine(new SemanticMergeEngine(tempDir,
                List.of(new Brakesystem2cadChangePropagationSpecification(),
                        new Cad2brakesystemChangePropagationSpecification()),
                createNonInteractiveProvider()));
        ModelMergeResult resultA = mmA.merge("branch-a");
        assertEquals(ModelMergeResult.MergeStatus.SUCCESS, resultA.getStatus(),
                "S6: branch-a merge must succeed (diameterInMM not yet in conflict)");

        //4.step: Try merging branch-b — must be blocked: main now has 350, branch-b has 330.
        MergeManager mmB = new MergeManager(tempDir);
        mmB.suppressTriggerFile();
        mmB.setPostMergeReload(() -> vsum.reload());
        mmB.addMergeListener(metricsListener);
        ModelMergeResult blocked = mmB.merge("branch-b");

        List<MergeAttemptMetricsResult> mergeMetrics = mergeAttemptMetricsBuffer.drain();
        System.out.println("S6 merge metrics: " + mergeMetrics);
        assertEquals(0.5f, mergeMetrics.get(mergeMetrics.size() - 1).branchesMergeSuccessRate(), 0.001f,
                "S6: 1 of 2 merge attempts succeeded, so the branch merge success rate must be 0.5");
        List<MergeConflictMetricsResult> propagationMetrics = mergeConflictMetricsBuffer.drain();
        System.out.println("S6 propagation metrics: " + propagationMetrics);

        //5.step: Verify the merge is blocked with a conflict on diameterInMM only.
        assertEquals(ModelMergeResult.MergeStatus.CONFLICTING, blocked.getStatus(),
                "S6: merge of branch-b must be blocked due to diameterInMM conflict");
        assertFalse(blocked.isSuccessful(),
                "S6: isSuccessful() must return false");
        assertNull(blocked.getMergeCommitSha(),
                "S6: no merge commit must be created for a blocked merge");
        assertTrue(blocked.getConflictingFiles().stream().anyMatch(d -> d.contains("diameterInMM")),
                "S6: conflict descriptor must identify diameterInMM as the conflicting feature");
        assertFalse(blocked.getConflictingFiles().stream().anyMatch(d -> d.contains("/type")),
                "S6: caliper type is non-conflicting and must not appear in conflict descriptors");

        // main state: still shows branch-a's value; blocked merge did not apply.
        assertEquals(350.0f, getDisk("disk1").getDiameterInMM(), 0.001f,
                "S6: disk1.diameterInMM must still be 350.0 (branch-a) after blocked merge");

        // XMI file must contain no Git conflict markers (semantic pre-check prevents JGit merge).
        String xmiContent = Files.readString(tempDir.resolve("brakesystem.model"));
        assertFalse(xmiContent.contains("<<<<<<<"),
                "S6: model file must not contain Git conflict markers after blocked semantic merge");
    }


    /**
     * S7: A harder scenario than S1-S6, where the one genuine merge conflict is buried among
     * several unrelated structural and attribute changes on both branches.
     *
     * <p>Branch A (from main): adds {@code disk2} (structural), and changes
     * {@code caliper1.pistonDiameterInMM} 54.0->58.0 and {@code disk1.diameterInMM}
     * 320.0->345.0.
     *
     * <p>Branch B (from main, in parallel): deletes {@code sensor1}, changes
     * {@code caliper1.type} "floating"->"fixed" (same element as branch A, different feature --
     * non-conflicting), changes {@code disk1.diameterInMM} 320.0->300.0 (the one genuine
     * conflict), and changes {@code disk1.ventilated} true->false.
     *
     * <p>Branch A merges cleanly first; branch B's merge is then blocked solely on
     * diameterInMM, and none of its other changes land.
     */
    @Test
    @DisplayName("S7: mixed structural/attribute changes across two branches, one genuine conflict")
    void s7MixedChangesWithPartialConflict() throws Exception {
        BranchManager branchMgr = new BranchManager(tempDir);
        branchMgr.setPostCheckoutHandler(new PostCheckoutHandler(vsum));

        //1.step: Branch A - add disk2 and change caliper1.pistonDiameterInMM and disk1's
        // diameter, batched into a single commit.
        branchMgr.createBranch("branch-a", BRANCH_MAIN);
        branchMgr.switchBranch("branch-a");
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();

            BrakeDisk disk2 = BrakesystemFactory.eINSTANCE.createBrakeDisk();
            disk2.setId("disk2");
            disk2.setDiameterInMM(310.0f);
            disk2.setBrakeDiskThicknessInMM(26.0f);
            disk2.setVentilated(false);
            bs.getBrakeComponents().add(disk2);

            BrakeCaliper caliper = bs.getBrakeComponents().stream()
                    .filter(c -> "caliper1".equals(c.getId()) && c instanceof BrakeCaliper)
                    .map(c -> (BrakeCaliper) c).findFirst()
                    .orElseThrow(() -> new AssertionError("caliper1 not found"));
            caliper.setPistonDiameterInMM(58.0f);

            BrakeDisk disk1 = bs.getBrakeComponents().stream()
                    .filter(c -> "disk1".equals(c.getId()) && c instanceof BrakeDisk)
                    .map(c -> (BrakeDisk) c).findFirst()
                    .orElseThrow(() -> new AssertionError("disk1 not found"));
            disk1.setDiameterInMM(345.0f);
        });
        commitAndWaitForChangelog(
                "branch-a: add disk2, change caliper1 pistonDiameter, change disk1 diameter",
                "branch-a");

        BasicMetricsResult branchABasicMetrics = drainBasicMetricsForLastCommit("S7 branch-a");
        ConsistencyOutcomeMetricsResult branchAConsistencyMetrics = drainConsistencyMetricsForLastCommit("S7 branch-a");
        PropagationBehaviourMetricsResult branchAPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S7 branch-a");
        printPropagationOverhead("S7 branch-a", branchABasicMetrics, branchAPropMetrics, branchAConsistencyMetrics);

        assertEquals(11, branchABasicMetrics.elementChangeSize(),
                "S7 branch-a: metrics must report eleven changed elements");
        assertEquals(0, branchAConsistencyMetrics.consistencyViolationCount(),
                "S7 branch-a: no consistency constraints should be violated after CPR propagation");

        assertEquals(9, branchAPropMetrics.executedCPRCount(),
                "S7 branch-a: nine CPRs must have executed");
        assertEquals(0.6956522f, branchAPropMetrics.impactScope(), 0.0001f,
                "S7 branch-a: about seven tenths of all recorded changes are consequential rather than original");

        //2.step: Branch B - delete sensor1, change caliper1.type, and change disk1's diameter
        // and ventilated, batched into a single commit.
        branchMgr.switchBranch(BRANCH_MAIN);
        branchMgr.createBranch("branch-b", BRANCH_MAIN);
        branchMgr.switchBranch("branch-b");
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();

            bs.getBrakeComponents().removeIf(c -> "sensor1".equals(c.getId()) && c instanceof ABSSensor);

            BrakeCaliper caliper = bs.getBrakeComponents().stream()
                    .filter(c -> "caliper1".equals(c.getId()) && c instanceof BrakeCaliper)
                    .map(c -> (BrakeCaliper) c).findFirst()
                    .orElseThrow(() -> new AssertionError("caliper1 not found"));
            caliper.setType("fixed");

            BrakeDisk disk1 = bs.getBrakeComponents().stream()
                    .filter(c -> "disk1".equals(c.getId()) && c instanceof BrakeDisk)
                    .map(c -> (BrakeDisk) c).findFirst()
                    .orElseThrow(() -> new AssertionError("disk1 not found"));
            disk1.setDiameterInMM(300.0f);
            disk1.setVentilated(false);
        });
        commitAndWaitForChangelog(
                "branch-b: remove sensor1, change caliper1 type, change disk1 diameter and ventilated",
                "branch-b");

        BasicMetricsResult branchBBasicMetrics = drainBasicMetricsForLastCommit("S7 branch-b");
        ConsistencyOutcomeMetricsResult branchBConsistencyMetrics = drainConsistencyMetricsForLastCommit("S7 branch-b");
        PropagationBehaviourMetricsResult branchBPropMetrics = drainPropagationBehaviourMetricsForLastCommit("S7 branch-b");
        printPropagationOverhead("S7 branch-b", branchBBasicMetrics, branchBPropMetrics, branchBConsistencyMetrics);

        assertEquals(11, branchBBasicMetrics.elementChangeSize(),
                "S7 branch-b: metrics must report eleven changed elements");
        assertEquals(2, branchBBasicMetrics.fileChangeSize(),
                "S7 branch-b: the deleted elements belong to the two model files, no further file changes");
        assertEquals(0, branchBConsistencyMetrics.consistencyViolationCount(),
                "S7 branch-b: no consistency constraints should be violated after CPR propagation");

        assertEquals(5, branchBPropMetrics.executedCPRCount(),
                "S7 branch-b: five CPRs must have executed");
        assertEquals(0.5833333f, branchBPropMetrics.impactScope(), 0.0001f,
                "S7 branch-b: a bit more than half of all recorded changes are consequential rather than original");

        //3.step: Merge branch-a into main -- must succeed, main has not diverged yet.
        branchMgr.switchBranch(BRANCH_MAIN);
        MergeManager mmA = new MergeManager(tempDir);
        mmA.suppressTriggerFile();
        mmA.setPostMergeReload(() -> vsum.reload());
        mmA.addMergeListener(metricsListener);
        mmA.setMergeEngine(new SemanticMergeEngine(tempDir,
                List.of(new Brakesystem2cadChangePropagationSpecification(),
                        new Cad2brakesystemChangePropagationSpecification()),
                createNonInteractiveProvider()));
        ModelMergeResult resultA = mmA.merge("branch-a");
        assertEquals(ModelMergeResult.MergeStatus.SUCCESS, resultA.getStatus(),
                "S7: branch-a merge must succeed (diameterInMM not yet in conflict)");

        assertTrue(getDiskPresent("disk2"), "S7: disk2 must be present on main after branch-a's merge");
        assertEquals(58.0f, getCaliper("caliper1").getPistonDiameterInMM(), 0.001f,
                "S7: caliper1.pistonDiameterInMM must be 58.0 (branch-a) after branch-a's merge");

        //4.step: Attempt merge of branch-b -- must be blocked, main now has 345, branch-b has 300.
        MergeManager mmB = new MergeManager(tempDir);
        mmB.suppressTriggerFile();
        mmB.setPostMergeReload(() -> vsum.reload());
        mmB.addMergeListener(metricsListener);
        ModelMergeResult blocked = mmB.merge("branch-b");

        List<MergeAttemptMetricsResult> mergeAttemptMetrics = mergeAttemptMetricsBuffer.drain();
        System.out.println("S7 merge attempt metrics: " + mergeAttemptMetrics);
        List<MergeConflictMetricsResult> mergeConflictMetrics = mergeConflictMetricsBuffer.drain();
        System.out.println("S7 merge conflict metrics: " + mergeConflictMetrics);

        assertEquals(0.5f, mergeAttemptMetrics.get(mergeAttemptMetrics.size() - 1).branchesMergeSuccessRate(), 0.001f,
                "S7: 1 of 2 merge attempts succeeded, so the branch merge success rate must be 0.5");

        MergeConflictMetricsResult blockedConflictMetrics = mergeConflictMetrics.get(mergeConflictMetrics.size() - 1);
        assertEquals(1, blockedConflictMetrics.semanticConflictCount(),
                "S7: exactly one genuine semantic conflict (disk1.diameterInMM) must be detected");
        assertEquals(0.1f, blockedConflictMetrics.conflictDensity(), 0.0001f,
                "S7: conflict density must be low given the many non-conflicting changes surrounding it");
        assertEquals(0.9f, blockedConflictMetrics.mergeOperationSuccessRate(), 0.0001f,
                "S7: the overwhelming majority of changed (element, feature) pairs merge without conflict");

        assertEquals(ModelMergeResult.MergeStatus.CONFLICTING, blocked.getStatus(),
                "S7: merge of branch-b must be blocked due to the diameterInMM conflict");
        assertFalse(blocked.isSuccessful(),
                "S7: isSuccessful() must return false");
        assertTrue(blocked.getConflictingFiles().stream().anyMatch(d -> d.contains("diameterInMM")),
                "S7: conflict descriptor must identify diameterInMM as the conflicting feature");
        assertFalse(blocked.getConflictingFiles().stream().anyMatch(d -> d.contains("/type")),
                "S7: caliper1.type is non-conflicting (different feature on the same element) and must not appear");
        assertFalse(blocked.getConflictingFiles().stream().anyMatch(d -> d.contains("ventilated")),
                "S7: disk1.ventilated is non-conflicting (touched only by branch-b) and must not appear");
        assertFalse(blocked.getConflictingFiles().stream().anyMatch(d -> d.contains("pistonDiameterInMM")),
                "S7: caliper1.pistonDiameterInMM is non-conflicting (touched only by branch-a) and must not appear");

        // main state: still shows branch-a's values; blocked merge did not apply any of branch-b.
        assertEquals(345.0f, getDisk("disk1").getDiameterInMM(), 0.001f,
                "S7: disk1.diameterInMM must still be 345.0 (branch-a) after the blocked merge");
        assertTrue(getDisk("disk1").isVentilated(),
                "S7: disk1.ventilated must still be true -- branch-b's change never landed and branch-a never touched it");
        assertEquals("floating", getCaliper("caliper1").getType(),
                "S7: caliper1.type must still be \"floating\" -- branch-b's change never landed");
        assertTrue(getSensorPresent("sensor1"),
                "S7: sensor1 must still be present on main -- branch-b's deletion never landed");

        // XMI file must contain no Git conflict markers (semantic pre-check prevents JGit merge).
        String xmiContent = Files.readString(tempDir.resolve("brakesystem.model"));
        assertFalse(xmiContent.contains("<<<<<<<"),
                "S7: model file must not contain Git conflict markers after blocked semantic merge");
    }
}
