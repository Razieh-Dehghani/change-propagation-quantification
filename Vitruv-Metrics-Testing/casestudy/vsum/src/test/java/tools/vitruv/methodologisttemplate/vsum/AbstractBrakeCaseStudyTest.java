package tools.vitruv.methodologisttemplate.vsum;

import brakesystem.*;
import edu.kit.ipd.sdq.metamodels.cad.BooleanParameter;
import edu.kit.ipd.sdq.metamodels.cad.CAD_Model;
import edu.kit.ipd.sdq.metamodels.cad.Namespace;
import edu.kit.ipd.sdq.metamodels.cad.NumericParameter;
import edu.kit.ipd.sdq.metamodels.cad.StringParameter;
import mir.reactions.brakesystem2cad.Brakesystem2cadChangePropagationSpecification;
import mir.reactions.cad2brakesystem.Cad2brakesystemChangePropagationSpecification;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.xmi.impl.XMIResourceFactoryImpl;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import tools.vitruv.change.atomic.uuid.Uuid;
import tools.vitruv.change.atomic.uuid.UuidResolver;
import tools.vitruv.change.interaction.InteractionResultProvider;
import tools.vitruv.change.interaction.UserInteractionOptions;
import tools.vitruv.change.propagation.ChangePropagationMode;
import tools.vitruv.change.propagation.ChangePropagationObservableRegistry;
import tools.vitruv.change.propagation.ChangePropagationSpecification;
import tools.vitruv.framework.views.CommittableView;
import tools.vitruv.framework.views.ViewTypeFactory;
import tools.vitruv.framework.vsum.VirtualModelBuilder;
import tools.vitruv.framework.vsum.branch.BranchAwareVirtualModel;
import tools.vitruv.framework.vsum.branch.handler.*;
import tools.vitruv.framework.vsum.branch.storage.EChangeToEntryConverter;
import tools.vitruv.framework.vsum.branch.util.PostCommitTriggerFile;
import tools.vitruv.framework.vsum.internal.InternalVirtualModel;
import tools.vitruv.framework.vsum.metrics.MetricsPropagationListener;
import tools.vitruv.framework.vsum.metrics.calculation.ConstraintCheckSummary;
import tools.vitruv.framework.vsum.metrics.calculation.PropagationBehaviourMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.ConsistencyOutcomeMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.PropagationBehaviourMetricsResult;
import tools.vitruv.framework.vsum.metrics.storage.BasicMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.ConsistencyOutcomeMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.MergeAttemptMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.MergeConflictMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.PropagationBehaviourMetricsBuffer;
import tools.vitruv.methodologisttemplate.vsum.metrics.PropagationOverheadCalculation;
import tools.vitruv.methodologisttemplate.vsum.metrics.PropagationOverheadResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Shared fixture and helpers for the brake system case study scenarios (S1-S7): VSUM/git
 * lifecycle setup and teardown, M1 model manipulation, M1/CAD consistency checking, metrics
 * draining, and the git/changelog synchronization helpers the watcher-based commit flow needs.
 */
abstract class AbstractBrakeCaseStudyTest {

    protected static final String BRANCH_MAIN = "main";

    @TempDir
    protected Path tempDir;

    protected Git git;
    protected InternalVirtualModel rawModel;
    protected BranchAwareVirtualModel vsum;
    protected VsumReloadWatcher reloadWatcher;
    protected VsumValidationWatcher validationWatcher;
    protected VsumMergeWatcher mergeWatcher;
    protected VsumPostCommitWatcher postCommitWatcher;
    protected MetricsPropagationListener metricsListener;
    protected BasicMetricsBuffer basicMetricsBuffer;
    protected MergeConflictMetricsBuffer mergeConflictMetricsBuffer;
    protected MergeAttemptMetricsBuffer mergeAttemptMetricsBuffer;
    protected PropagationBehaviourMetricsBuffer propBehaviourMetricsBuffer;
    protected ConsistencyOutcomeMetricsBuffer consOutcomMetricsBuffer;

    @BeforeAll
    static void registerResourceFactory() {
        // Required for EMF to serialize and deserialize XMI model files (.model, .cad).
        // Without this, Resource.createResource() returns null and commitChanges() throws NPE
        // deep inside DefaultStateBasedResolutionStrategy.
        Resource.Factory.Registry.INSTANCE.getExtensionToFactoryMap().put("*", new XMIResourceFactoryImpl());
    }

    @BeforeEach
    void setUp() throws Exception {
        git = Git.init().setDirectory(tempDir.toFile()).setInitialBranch(BRANCH_MAIN).call();
        git.commit().setMessage("init").setAllowEmpty(true).setAuthor("test", "test@test").call();

        rawModel = new VirtualModelBuilder()
                .withStorageFolder(tempDir)
                .withUserInteractorForResultProvider(createNonInteractiveProvider())
                .withChangePropagationSpecifications(changePropagationSpecifications())
                .buildAndInitialize();
        rawModel.setChangePropagationMode(ChangePropagationMode.TRANSITIVE_CYCLIC);

        vsum = new BranchAwareVirtualModel(tempDir, rawModel);

        // liveUuidResolver(): so the converter re-fetches the resolver on every lookup
        // BranchAwareVirtualModel.reload() replaces the VSUM's UuidResolver instance, 
        // and this buffer/converter outlives many such reloads across a single test
        basicMetricsBuffer = new BasicMetricsBuffer(
                vsum, new EChangeToEntryConverter(liveUuidResolver()), vsum.getChangeBuffer());
        // Must be the same instance registered as the ChangePropagationObserver below, so the
        // CPRCounter it accumulates is the one the buffer reads from.
        PropagationBehaviourMetricsCalculation propBehaviourCalculation = new PropagationBehaviourMetricsCalculation();
        propBehaviourMetricsBuffer = new PropagationBehaviourMetricsBuffer(propBehaviourCalculation);
        mergeConflictMetricsBuffer = new MergeConflictMetricsBuffer();
        mergeAttemptMetricsBuffer = new MergeAttemptMetricsBuffer();
        consOutcomMetricsBuffer = new ConsistencyOutcomeMetricsBuffer(this::checkBrakeSystemConsistency);
        metricsListener = new MetricsPropagationListener(
                basicMetricsBuffer, mergeConflictMetricsBuffer, mergeAttemptMetricsBuffer,
                propBehaviourMetricsBuffer, consOutcomMetricsBuffer);
        vsum.addChangePropagationListener(metricsListener);
        ((ChangePropagationObservableRegistry) rawModel).registerObserver(propBehaviourCalculation);

        reloadWatcher = new VsumReloadWatcher(vsum, tempDir);
        validationWatcher = new VsumValidationWatcher(vsum, tempDir);
        mergeWatcher = new VsumMergeWatcher(vsum, tempDir);
        postCommitWatcher = new VsumPostCommitWatcher(tempDir);
        postCommitWatcher.attachSemanticChangeTracking(
                vsum.getChangeBuffer(), vsum::getUuidResolver, vsum::getViewSourceModels);
        reloadWatcher.start();
        validationWatcher.start();
        mergeWatcher.start();
        postCommitWatcher.start();

        // Register M1 root. The BrakesystemInsertedAsRoot reaction creates the CAD_Model
        // automatically and persists it at example.cad.
        modifyView(getBrakesystemView(), v -> v.registerRoot(BrakesystemFactory.eINSTANCE.createBrakesystem(),
                                                             URI.createFileURI(tempDir.toString() + "/brakesystem.model")));

        // Establish full initial state
        addSensor("sensor1", 42.5f, 4);
        addCaliper("caliper1", 54.0f, "floating");
        addDisk("disk1", 320.0f, 28.0f, true);
        commitAndWaitForChangelog("initial: add sensor1, caliper1, disk1", BRANCH_MAIN);

        // Discard metrics captured during baseline setup
        mergeConflictMetricsBuffer.drain();
        basicMetricsBuffer.drain();
        consOutcomMetricsBuffer.drain();
        propBehaviourMetricsBuffer.drain();
    }

    /**
     * Wraps a {@link UuidResolver} that forwards every call to {@code vsum.getUuidResolver()} at
     * call time. {@code EChangeToEntryConverter} keeps whatever resolver it is constructed with for its entire lifetime, 
     * but {@link BranchAwareVirtualModel#reload()} replaces the VSUM's resolver with a brand-new instance. 
     * Since {@code basicMetricsBuffer} is built once in {@link #setUp()} and lives across every branch switch
     * in a test, handing it a plain resolver snapshot would go stale after the first checkout and
     * every later UUID lookup would fall back to {@code "unknown"}.
     */
    private UuidResolver liveUuidResolver() {
        return new UuidResolver() {
            @Override
            public Uuid getUuid(EObject eObject) {
                return vsum.getUuidResolver().getUuid(eObject);
            }

            @Override
            public EObject getEObject(Uuid uuid) {
                return vsum.getUuidResolver().getEObject(uuid);
            }

            @Override
            public Uuid generateUuid(EObject eObject) {
                return vsum.getUuidResolver().generateUuid(eObject);
            }

            @Override
            public void registerEObject(Uuid uuid, EObject eObject) {
                vsum.getUuidResolver().registerEObject(uuid, eObject);
            }

            @Override
            public void unregisterEObject(Uuid uuid, EObject eObject) {
                vsum.getUuidResolver().unregisterEObject(uuid, eObject);
            }

            @Override
            public Resource getResource(URI uri) {
                return vsum.getUuidResolver().getResource(uri);
            }

            @Override
            public void endTransaction() {
                vsum.getUuidResolver().endTransaction();
            }

            @Override
            public void resolveResources(
                    Map<Resource, Resource> sourceToTargetResourceMapping, UuidResolver targetUuidResolver) {
                vsum.getUuidResolver().resolveResources(sourceToTargetResourceMapping, targetUuidResolver);
            }

            @Override
            public void storeAtUri(URI uri) throws IOException {
                vsum.getUuidResolver().storeAtUri(uri);
            }

            @Override
            public void loadFromUri(URI uri) throws IOException {
                vsum.getUuidResolver().loadFromUri(uri);
            }
        };
    }

    /**
     * The consistency preservation rules of the V-SUM under test. S1-S7 use the two models of
     * the case study (brake system and CAD); subclasses may add further models.
     */
    protected List<ChangePropagationSpecification> changePropagationSpecifications() {
        return List.of(
                new Brakesystem2cadChangePropagationSpecification(),
                new Cad2brakesystemChangePropagationSpecification());
    }

    @AfterEach
    void tearDown() {
        if (validationWatcher != null) validationWatcher.stop();
        if (reloadWatcher != null) reloadWatcher.stop();
        if (mergeWatcher != null) mergeWatcher.stop();
        if (postCommitWatcher != null) postCommitWatcher.stop();
        if (git != null) git.close();
    }


    // ---- Helpers: model manipulation ----


    protected void addDisk(String id, float diameterInMM, float thicknessInMM, boolean ventilated) {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            BrakeDisk disk = BrakesystemFactory.eINSTANCE.createBrakeDisk();
            disk.setId(id);
            disk.setDiameterInMM(diameterInMM);
            disk.setBrakeDiskThicknessInMM(thicknessInMM);
            disk.setVentilated(ventilated);
            bs.getBrakeComponents().add(disk);
        });
    }

    protected void addSensor(String id, float lengthInMM, int numberOfPins) {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            ABSSensor sensor = BrakesystemFactory.eINSTANCE.createABSSensor();
            sensor.setId(id);
            sensor.setLengthInMM(lengthInMM);
            sensor.setNumberOfPins(numberOfPins);
            bs.getBrakeComponents().add(sensor);
        });
    }

    protected void addCaliper(String id, float pistonDiameterInMM, String caliperType) {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            BrakeCaliper caliper = BrakesystemFactory.eINSTANCE.createBrakeCaliper();
            caliper.setId(id);
            caliper.setPistonDiameterInMM(pistonDiameterInMM);
            caliper.setType(caliperType);
            bs.getBrakeComponents().add(caliper);
        });
    }

    protected void changeDiameter(String diskId, float newDiameter) {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            bs.getBrakeComponents().stream()
                    .filter(c -> diskId.equals(c.getId()) && c instanceof BrakeDisk)
                    .map(c -> (BrakeDisk) c)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Disk '" + diskId + "' not found"))
                    .setDiameterInMM(newDiameter);
        });
    }

    protected BrakeDisk getDisk(String id) {
        CommittableView view = getBrakesystemView();
        return view.getRootObjects(Brakesystem.class).stream().findFirst()
                .flatMap(bs -> bs.getBrakeComponents().stream()
                        .filter(c -> id.equals(c.getId()) && c instanceof BrakeDisk)
                        .map(c -> (BrakeDisk) c)
                        .findFirst())
                .orElseThrow(() -> new AssertionError("Disk '" + id + "' not found in M1 view"));
    }

    protected boolean getDiskPresent(String id) {
        CommittableView view = getBrakesystemView();
        return view.getRootObjects(Brakesystem.class).stream().findFirst()
                .map(bs -> bs.getBrakeComponents().stream()
                        .anyMatch(c -> id.equals(c.getId()) && c instanceof BrakeDisk))
                .orElse(false);
    }

    protected boolean getSensorPresent(String id) {
        CommittableView view = getBrakesystemView();
        return view.getRootObjects(Brakesystem.class).stream().findFirst()
                .map(bs -> bs.getBrakeComponents().stream()
                        .anyMatch(c -> id.equals(c.getId()) && c instanceof ABSSensor))
                .orElse(false);
    }

    protected boolean getCaliperPresent(String id) {
        CommittableView view = getBrakesystemView();
        return view.getRootObjects(Brakesystem.class).stream().findFirst()
                .map(bs -> bs.getBrakeComponents().stream()
                        .anyMatch(c -> id.equals(c.getId()) && c instanceof BrakeCaliper))
                .orElse(false);
    }

    protected void removeDisk(String id) {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            bs.getBrakeComponents().removeIf(c -> id.equals(c.getId()) && c instanceof BrakeDisk);
        });
    }

    protected void changeSensorLength(String sensorId, float newLength) {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            bs.getBrakeComponents().stream()
                    .filter(c -> sensorId.equals(c.getId()) && c instanceof ABSSensor)
                    .map(c -> (ABSSensor) c)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Sensor '" + sensorId + "' not found"))
                    .setLengthInMM(newLength);
        });
    }

    protected void changeCaliperType(String caliperID, String newType) {
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            bs.getBrakeComponents().stream()
                    .filter(c -> caliperID.equals(c.getId()) && c instanceof BrakeCaliper)
                    .map(c -> (BrakeCaliper) c)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Caliper '" + caliperID + "' not found"))
                    .setType(newType);
        });
    }

    protected ABSSensor getSensor(String id) {
        CommittableView view = getBrakesystemView();
        return view.getRootObjects(Brakesystem.class).stream().findFirst()
                .flatMap(bs -> bs.getBrakeComponents().stream()
                        .filter(c -> id.equals(c.getId()) && c instanceof ABSSensor)
                        .map(c -> (ABSSensor) c)
                        .findFirst())
                .orElseThrow(() -> new AssertionError("Sensor '" + id + "' not found in M1 view"));
    }

    protected BrakeCaliper getCaliper(String id) {
        CommittableView view = getBrakesystemView();
        return view.getRootObjects(Brakesystem.class).stream().findFirst()
                .flatMap(bs -> bs.getBrakeComponents().stream()
                        .filter(c -> id.equals(c.getId()) && c instanceof BrakeCaliper)
                        .map(c -> (BrakeCaliper) c)
                        .findFirst())
                .orElseThrow(() -> new AssertionError("Caliper '" + id + "' not found in M1 view"));
    }

    protected boolean getCadNamespacePresent(String id) {
        CommittableView view = getCadView();
        return view.getRootObjects(CAD_Model.class).stream().findFirst()
                .map(cad -> cad.getNamespaces().stream().anyMatch(ns -> id.equals(ns.getId())))
                .orElse(false);
    }

    protected float getNumericParamValue(String namespaceId, String paramName) {
        CommittableView view = getCadView();
        return view.getRootObjects(CAD_Model.class).stream().findFirst()
                .flatMap(cad -> cad.getNamespaces().stream()
                        .filter(ns -> namespaceId.equals(ns.getId()))
                        .findFirst())
                .flatMap(ns -> ns.getParameters().stream()
                        .filter(p -> paramName.equals(p.getName()) && p instanceof NumericParameter)
                        .map(p -> (NumericParameter) p)
                        .findFirst())
                .map(NumericParameter::getValue)
                .orElseThrow(() -> new AssertionError(
                        "NumericParameter '" + paramName + "' not found in CAD namespace '" + namespaceId + "'"));
    }

    protected boolean getBooleanParamValue(String namespaceId, String paramName) {
        CommittableView view = getCadView();
        return view.getRootObjects(CAD_Model.class).stream().findFirst()
                .flatMap(cad -> cad.getNamespaces().stream()
                        .filter(ns -> namespaceId.equals(ns.getId()))
                        .findFirst())
                .flatMap(ns -> ns.getParameters().stream()
                        .filter(p -> paramName.equals(p.getName()) && p instanceof BooleanParameter)
                        .map(p -> (BooleanParameter) p)
                        .findFirst())
                .map(BooleanParameter::isValue)
                .orElseThrow(() -> new AssertionError(
                        "BooleanParameter '" + paramName + "' not found in CAD namespace '" + namespaceId + "'"));
    }

    /**
     * Directly edits {@code example.cad} on disk via a standalone {@link ResourceSet}, bypassing
     * Vitruvius and its change propagation entirely -- simulating an external tool modifying the
     * CAD file without going through the V-SUM.
     */
    protected void corruptCadDiameterOnDisk(String diskId, float corruptedValue) throws IOException {
        ResourceSet resourceSet = new ResourceSetImpl();
        Resource cadResource = resourceSet.getResource(
                URI.createFileURI(tempDir.resolve("example.cad").toString()), true);
        CAD_Model cad = (CAD_Model) cadResource.getContents().get(0);
        NumericParameter diameter = cad.getNamespaces().stream()
                .filter(ns -> diskId.equals(ns.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("CAD namespace '" + diskId + "' not found"))
                .getParameters().stream()
                .filter(p -> "Diameter".equals(p.getName()) && p instanceof NumericParameter)
                .map(p -> (NumericParameter) p)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Diameter parameter not found for '" + diskId + "'"));
        diameter.setValue(corruptedValue);
        cadResource.save(Map.of());
    }

    // ---- Helpers: consistency checking ----


    /**
     * Evaluates, for every M1 brake component, whether its attributes match the corresponding
     * CAD namespace's parameters. Each checked attribute (plus the namespace's existence) counts 
     * as one evaluated constraint. A missing namespace or a mismatched value counts as one violation.
     */
    protected ConstraintCheckSummary checkBrakeSystemConsistency() {
        Brakesystem bs = findRoot(Brakesystem.class);
        CAD_Model cad = findRoot(CAD_Model.class);

        int totalEvaluated = 0;
        int violated = 0;
        for (BrakeComponent component : bs.getBrakeComponents()) {
            Namespace namespace = cad.getNamespaces().stream()
                    .filter(ns -> component.getId().equals(ns.getId()))
                    .findFirst()
                    .orElse(null);
            totalEvaluated++;
            if (namespace == null) {
                violated++;
                continue;
            }

            if (component instanceof BrakeDisk disk) {
                totalEvaluated += 3;
                if (numericParamMismatches(namespace, "Diameter", disk.getDiameterInMM())) violated++;
                if (numericParamMismatches(namespace, "Brake Disk Thickness", disk.getBrakeDiskThicknessInMM())) violated++;
                if (booleanParamMismatches(namespace, "Ventilated", disk.isVentilated())) violated++;
            } else if (component instanceof ABSSensor sensor) {
                totalEvaluated += 2;
                if (numericParamMismatches(namespace, "Sensor Length", sensor.getLengthInMM())) violated++;
                if (numericParamMismatches(namespace, "Number Of Pins", sensor.getNumberOfPins())) violated++;
            } else if (component instanceof BrakeCaliper caliper) {
                totalEvaluated += 2;
                if (numericParamMismatches(namespace, "Piston Diameter", caliper.getPistonDiameterInMM())) violated++;
                if (stringParamMismatches(namespace, "Caliper Type", caliper.getType())) violated++;
            }
        }
        return new ConstraintCheckSummary(totalEvaluated, violated);
    }

    protected boolean numericParamMismatches(Namespace namespace, String paramName, float expected) {
        return namespace.getParameters().stream()
                .filter(p -> paramName.equals(p.getName()) && p instanceof NumericParameter)
                .map(p -> (NumericParameter) p)
                .findFirst()
                .map(p -> Math.abs(p.getValue() - expected) > 0.001f)
                .orElse(true);
    }

    protected boolean booleanParamMismatches(Namespace namespace, String paramName, boolean expected) {
        return namespace.getParameters().stream()
                .filter(p -> paramName.equals(p.getName()) && p instanceof BooleanParameter)
                .map(p -> (BooleanParameter) p)
                .findFirst()
                .map(p -> p.isValue() != expected)
                .orElse(true);
    }

    protected boolean stringParamMismatches(Namespace namespace, String paramName, String expected) {
        return namespace.getParameters().stream()
                .filter(p -> paramName.equals(p.getName()) && p instanceof StringParameter)
                .map(p -> (StringParameter) p)
                .findFirst()
                .map(p -> !p.getValue().equals(expected))
                .orElse(true);
    }

    protected <T extends EObject> T findRoot(Class<T> type) {
        return rawModel.getViewSourceModels().stream()
                .flatMap(resource -> resource.getContents().stream())
                .filter(type::isInstance)
                .map(type::cast)
                .findFirst()
                .orElseThrow(() -> new AssertionError(type.getSimpleName() + " root not found in VSUM resources"));
    }

    protected CommittableView getBrakesystemView() {
        var selector = rawModel.createSelector(ViewTypeFactory.createIdentityMappingViewType("brakecase"));
        selector.getSelectableElements().stream().filter(e -> e instanceof Brakesystem).forEach(e -> selector.setSelected(e, true));
        return selector.createView().withChangeRecordingTrait();
    }

    protected CommittableView getCadView() {
        var selector = rawModel.createSelector(ViewTypeFactory.createIdentityMappingViewType("brakecase"));
        selector.getSelectableElements().stream().filter(e -> e instanceof CAD_Model).forEach(e -> selector.setSelected(e, true));
        return selector.createView().withChangeRecordingTrait();
    }

    // ---- Helpers: metrics draining ----


    /**
     * Drains the basic metrics result for the propagation triggered by the commit just made 
     * and prints a summary so the computed metrics are visible in the test log.
     */
    protected BasicMetricsResult drainBasicMetricsForLastCommit(String label) {
        List<BasicMetricsResult> results = basicMetricsBuffer.drain();
        assertFalse(results.isEmpty(),
                label + ": expected a basic metrics result to have been recorded");
        BasicMetricsResult metrics = results.get(results.size() - 1);
        System.out.println(label + " basic metrics: " + metrics);
        return metrics;
    }

    /**
     * Drains the consistency outcome metrics result for the propagation triggered by the
     * commit just made and prints a summary so the computed metrics are visible in the test log.
     */
    protected ConsistencyOutcomeMetricsResult drainConsistencyMetricsForLastCommit(String label) {
        List<ConsistencyOutcomeMetricsResult> results = consOutcomMetricsBuffer.drain();
        assertFalse(results.isEmpty(),
                label + ": expected a consistency outcome metrics result to have been recorded");
        ConsistencyOutcomeMetricsResult metrics = results.get(results.size() - 1);
        System.out.println(label + " consistency outcome metrics: " + metrics);
        return metrics;
    }

    /**
     * Drains the propagation behaviour metrics result for the propagation triggered by the commit just made 
     * and prints a summary so the computed metrics are visible in the test log.
     */
    protected PropagationBehaviourMetricsResult drainPropagationBehaviourMetricsForLastCommit(String label) {
        List<PropagationBehaviourMetricsResult> results = propBehaviourMetricsBuffer.drain();
        assertFalse(results.isEmpty(),
                label + ": expected a propagation behaviour metrics result to have been recorded");
        PropagationBehaviourMetricsResult metrics = results.get(results.size() - 1);
        System.out.println(label + " propagation behaviour metrics: " + metrics);
        return metrics;
    }

    /**
     * Computes and prints the metrics-calculation overhead for one propagation.
     */
    protected PropagationOverheadResult printPropagationOverhead(String label, BasicMetricsResult basicMetrics,
            PropagationBehaviourMetricsResult propMetrics, ConsistencyOutcomeMetricsResult consistencyMetrics) {
        PropagationOverheadResult overhead =
                PropagationOverheadCalculation.computeMetrics(basicMetrics, propMetrics, consistencyMetrics);
        System.out.println(label + " propagation overhead: " + overhead);
        return overhead;
    }

    // ---- Helpers: git / changelog synchronization ----


    protected void modifyView(CommittableView view, Consumer<CommittableView> modification) {
        modification.accept(view);
        view.commitChanges();
    }

    /**
     * @author Linh Nyguen Phoung
     * Commits all staged changes, writes a {@link PostCommitTriggerFile} so
     * {@link VsumPostCommitWatcher} generates a changelog, and waits until that changelog
     * appears in the Git object store. Brackets the call with {@link #waitForGitIndexUnlocked}
     * to avoid racing with the watcher's own git.add()+git.commit() cycle.
     */
    protected void commitAndWaitForChangelog(String message, String branch) throws Exception {
        waitForGitIndexUnlocked(tempDir, 3_000);
        git.add().addFilepattern(".").call();
        git.commit().setMessage(message).setAuthor("test", "test@test").call();
        String sha = git.getRepository().resolve("HEAD").getName();
        new PostCommitTriggerFile(tempDir).createTrigger(sha, branch);
        String relPath = ".vitruvius/changelogs/" + branch + "/json/" + sha.substring(0, 7) + ".json";
        waitForChangelogInObjectStore(tempDir, branch, relPath, 10_000);
        waitForGitIndexUnlocked(tempDir, 3_000);
        git.reset().setMode(org.eclipse.jgit.api.ResetCommand.ResetType.MIXED).setRef("HEAD").call();
    }

    /**
     * @author Linh Nyguen Phoung
     */
    protected static void waitForChangelogInObjectStore(Path repoRoot, String branchName, String relPath, long timeoutMs) throws InterruptedException, IOException {
        long deadline = java.lang.System.currentTimeMillis() + timeoutMs;
        while (java.lang.System.currentTimeMillis() < deadline) {
            try (org.eclipse.jgit.api.Git g = org.eclipse.jgit.api.Git.open(repoRoot.toFile());
                 org.eclipse.jgit.revwalk.RevWalk walk =
                         new org.eclipse.jgit.revwalk.RevWalk(g.getRepository())) {
                org.eclipse.jgit.lib.ObjectId head =
                        g.getRepository().resolve("refs/heads/" + branchName);
                if (head != null) {
                    org.eclipse.jgit.revwalk.RevCommit commit = walk.parseCommit(head);
                    try (org.eclipse.jgit.treewalk.TreeWalk tw =
                                 org.eclipse.jgit.treewalk.TreeWalk.forPath(
                                         g.getRepository(), relPath, commit.getTree())) {
                        if (tw != null) return;
                    }
                }
            } catch (Exception ignored) {
            }
            Thread.sleep(100);
        }
    }

    /**
     * @author Linh Nyguen Phoung
     */
    // Polls until the git index lock is absent for 4 consecutive checks (~200 ms total).
    // The background watcher does git.add() then git.commit(), releasing the lock briefly
    // between the two calls. A stable-absence window of 200 ms spans that gap reliably.
    protected static void waitForGitIndexUnlocked(Path repoRoot, long timeoutMs) throws InterruptedException {
        Path lockFile = repoRoot.resolve(".git/index.lock");
        long deadline = java.lang.System.currentTimeMillis() + timeoutMs;
        int stable = 0;
        while (java.lang.System.currentTimeMillis() < deadline) {
            if (!Files.exists(lockFile)) {
                if (++stable >= 4) return;
            } else {
                stable = 0;
            }
            Thread.sleep(50);
        }
    }

    /**
     * @author Linh Nyguen Phoung
     */
    // Returns a provider that auto-confirms all interactions so tests never block waiting for user input.
    protected static InteractionResultProvider createNonInteractiveProvider() {
        return new InteractionResultProvider() {
            @Override
            public boolean getConfirmationInteractionResult(UserInteractionOptions.WindowModality m, String title, String message, String pos, String neg, String cancel) {
                return true;
            }

            @Override
            public void getNotificationInteractionResult(UserInteractionOptions.WindowModality m, String title, String message, String pos, UserInteractionOptions.NotificationType type) {
            }

            @Override
            public String getTextInputInteractionResult(UserInteractionOptions.WindowModality m, String title, String message, String pos, String cancel, UserInteractionOptions.InputValidator v) {
                return "";
            }

            @Override
            public int getMultipleChoiceSingleSelectionInteractionResult(UserInteractionOptions.WindowModality m, String title, String message, String pos, String cancel, Iterable<String> choices) {
                return 0;
            }

            @Override
            public Iterable<Integer> getMultipleChoiceMultipleSelectionInteractionResult(UserInteractionOptions.WindowModality m, String title, String message, String pos, String cancel, Iterable<String> choices) {
                return List.of(0);
            }
        };
    }
}
