You are given a small model-driven engineering setup built with the Vitruvius framework. Several
models are kept consistent by consistency preservation rules (CPRs): when a user edits one model,
the CPRs react and apply follow-up changes to the other models. Your task is to estimate, by
reasoning about the models and the rules, the values of a set of metrics that describe one such
change propagation. Do not write or execute code; reason from the material below.

## Models

**BrakeSystem model** (file `brakesystem.model`)

- `Brakesystem`: root element; contains any number of `brakeComponents`
- `BrakeDisk` (a brake component): `id : String`, `diameterInMM : float`, `brakeDiskThicknessInMM : float`, `ventilated : boolean`
- `ABSSensor` (a brake component): `id : String`, `lengthInMM : float`, `numberOfPins : int`
- `BrakeCaliper` (a brake component): `id : String`, `pistonDiameterInMM : float`, `type : String`

**CAD model** (file `example.cad`)

- `CAD_Model`: root element; contains any number of `namespaces`
- `Namespace`: `id : String`; contains any number of `parameters`
- `NumericParameter`: `name : String`, `value : float`
- `StringParameter`: `name : String`, `value : String`
- `BooleanParameter`: `name : String`, `value : boolean`

## How changes are recorded and propagated

Every edit is recorded as a sequence of *atomic changes*:

- creating an element is one atomic change;
- inserting an element into a containment reference (e.g., a disk into `brakeComponents`) is one
  atomic change, which affects the containing element;
- assigning an attribute value is one atomic change, but only if the value actually changes.
  Assigning the default value of the type to a new element (`false`, `0`, no string) is not a change;
- deleting an element consists of one atomic change that removes it from its containment
  reference and one atomic change that deletes the element; every element contained in the
  deleted element is deleted by one further atomic change each.

The atomic changes performed by the user are the *original changes*. The framework hands them to
the CPRs. The atomic changes that the CPRs perform are the *consequential changes*. Consequential
changes are again handed to the CPRs and may trigger further CPRs, until no CPR produces a change
anymore. A CPR may execute without changing anything.

## Consistency preservation rules

File `brakesystem2cad.reactions`:

```
import java.io.File;

import "http://vitruv.tools/methodologisttemplate/brakesystem" as brakesystem
import "http://sdq.ipd.kit.edu/metamodels/cad" as cad

reactions: brakesystem2cad
in reaction to changes in brakesystem
execute actions in cad

// the Brakesystem is the root element of the brakesystem model; a corresponding CAD_Model
// is created as the root of the cad model and persisted next to it.
reaction BrakesystemInsertedAsRoot {
	after element brakesystem::Brakesystem inserted as root
	call createAndRegisterCadModel(newValue)
}

routine createAndRegisterCadModel(brakesystem::Brakesystem system) {
	match {
		require absence of cad::CAD_Model corresponding to system
	}
	create {
		val cadModel = new cad::CAD_Model
	}
	update {
		persistProjectRelative(system, cadModel, new File("").toString() + "example.cad")
		addCorrespondenceBetween(system, cadModel)
	}
}

// ---- BRAKEDISK ----
// a BrakeDisk is mapped to a Namespace holding its numeric parameters in the CAD model.
reaction BrakeDiskInsertedIntoBrakesystem {
	after element brakesystem::BrakeDisk inserted in brakesystem::Brakesystem[brakeComponents]
	call createDiskNamespace(affectedEObject, newValue)
}

routine createDiskNamespace(brakesystem::Brakesystem system, brakesystem::BrakeDisk disk) {
	match {
		require absence of cad::Namespace corresponding to disk
		val cadModel = retrieve cad::CAD_Model corresponding to system
	}
	create {
		val namespace = new cad::Namespace
		val diameter = new cad::NumericParameter
		val thickness = new cad::NumericParameter
		val ventilated = new cad::BooleanParameter
	}
	update {
		namespace.id = disk.id
		diameter.name = "Diameter"
		diameter.value = disk.diameterInMM
		thickness.name = "Brake Disk Thickness"
		thickness.value = disk.brakeDiskThicknessInMM
		ventilated.name = "Ventilated"
		ventilated.value = disk.ventilated
		namespace.parameters.add(diameter)
		namespace.parameters.add(thickness)
		namespace.parameters.add(ventilated)
		cadModel.namespaces.add(namespace)
		addCorrespondenceBetween(disk, namespace)
	}
}

reaction DiskDiameterChanged {
	after attribute replaced at brakesystem::BrakeDisk[diameterInMM]
	call updateDiskDiameter(affectedEObject)
}

routine updateDiskDiameter(brakesystem::BrakeDisk disk) {
	match {
		val namespace = retrieve cad::Namespace corresponding to disk
	}
	update {
		val diameter = namespace.parameters.filter(edu.kit.ipd.sdq.metamodels.cad.NumericParameter).findFirst[name == "Diameter"]
		diameter.value = disk.diameterInMM
	}
}

reaction DiskThicknessChanged {
	after attribute replaced at brakesystem::BrakeDisk[brakeDiskThicknessInMM]
	call updateDiskThickness(affectedEObject)
}

routine updateDiskThickness(brakesystem::BrakeDisk disk) {
	match {
		val namespace = retrieve cad::Namespace corresponding to disk
	}
	update {
		val thickness = namespace.parameters.filter(edu.kit.ipd.sdq.metamodels.cad.NumericParameter).findFirst[name == "Brake Disk Thickness"]
		thickness.value = disk.brakeDiskThicknessInMM
	}
}

reaction DiskVentilatedChanged {
	after attribute replaced at brakesystem::BrakeDisk[ventilated]
	call updateDiskVentilated(affectedEObject)
}

routine updateDiskVentilated(brakesystem::BrakeDisk disk) {
	match {
		val namespace = retrieve cad::Namespace corresponding to disk
	}
	update {
		val ventilated = namespace.parameters.filter(edu.kit.ipd.sdq.metamodels.cad.BooleanParameter).findFirst[name == "Ventilated"]
		ventilated.value = disk.ventilated
	}
}

reaction BrakeDiskDeleted {
	after element brakesystem::BrakeDisk deleted
	call deleteDiskNamespace(affectedEObject)
}

routine deleteDiskNamespace(brakesystem::BrakeDisk disk) {
	match {
		val namespace = retrieve cad::Namespace corresponding to disk
	}
	update {
		removeObject(namespace)
		removeCorrespondenceBetween(disk, namespace)
	}
}

// ---- ABSSENSOR ----
// an ABSSensor is mapped to a Namespace holding its numeric parameters in the CAD model.
reaction ABSSensorInsertedIntoBrakesystem {
	after element brakesystem::ABSSensor inserted in brakesystem::Brakesystem[brakeComponents]
	call createSensorNamespace(affectedEObject, newValue)
}

routine createSensorNamespace(brakesystem::Brakesystem system, brakesystem::ABSSensor sensor) {
	match {
		require absence of cad::Namespace corresponding to sensor
		val cadModel = retrieve cad::CAD_Model corresponding to system
	}
	create {
		val namespace = new cad::Namespace
		val length = new cad::NumericParameter
		val numberOfPins = new cad::NumericParameter
	}
	update {
		namespace.id = sensor.id
		length.name = "Sensor Length"
		length.value = sensor.lengthInMM
		numberOfPins.name = "Number Of Pins"
		numberOfPins.value = sensor.numberOfPins
		namespace.parameters.add(length)
		namespace.parameters.add(numberOfPins)
		cadModel.namespaces.add(namespace)
		addCorrespondenceBetween(sensor, namespace)
	}
}

reaction SensorLengthChanged {
	after attribute replaced at brakesystem::ABSSensor[lengthInMM]
	call updateSensorLength(affectedEObject)
}

routine updateSensorLength(brakesystem::ABSSensor sensor) {
	match {
		val namespace = retrieve cad::Namespace corresponding to sensor
	}
	update {
		val length = namespace.parameters.filter(edu.kit.ipd.sdq.metamodels.cad.NumericParameter).findFirst[name == "Sensor Length"]
		length.value = sensor.lengthInMM
	}
}

reaction SensorNumberOfPinsChanged {
	after attribute replaced at brakesystem::ABSSensor[numberOfPins]
	call updateSensorNumberOfPins(affectedEObject)
}

routine updateSensorNumberOfPins(brakesystem::ABSSensor sensor) {
	match {
		val namespace = retrieve cad::Namespace corresponding to sensor
	}
	update {
		val numberOfPins = namespace.parameters.filter(edu.kit.ipd.sdq.metamodels.cad.NumericParameter).findFirst[name == "Number Of Pins"]
		numberOfPins.value = sensor.numberOfPins
	}
}

reaction ABSSensorDeleted {
	after element brakesystem::ABSSensor deleted
	call deleteSensorNamespace(affectedEObject)
}

routine deleteSensorNamespace(brakesystem::ABSSensor sensor) {
	match {
		val namespace = retrieve cad::Namespace corresponding to sensor
	}
	update {
		removeObject(namespace)
		removeCorrespondenceBetween(sensor, namespace)
	}
}

// ---- BRAKECALIPER ----
// a BrakeCaliper is mapped to a Namespace holding its numeric and string parameters in the CAD model.
reaction BrakeCaliperInsertedIntoBrakesystem {
	after element brakesystem::BrakeCaliper inserted in brakesystem::Brakesystem[brakeComponents]
	call createCaliperNamespace(affectedEObject, newValue)
}

routine createCaliperNamespace(brakesystem::Brakesystem system, brakesystem::BrakeCaliper caliper) {
	match {
		require absence of cad::Namespace corresponding to caliper
		val cadModel = retrieve cad::CAD_Model corresponding to system
	}
	create {
		val namespace = new cad::Namespace
		val pistonDiameter = new cad::NumericParameter
		val type = new cad::StringParameter
	}
	update {
		namespace.id = caliper.id
		pistonDiameter.name = "Piston Diameter"
		pistonDiameter.value = caliper.pistonDiameterInMM
		type.name = "Caliper Type"
		type.value = caliper.type
		namespace.parameters.add(pistonDiameter)
		namespace.parameters.add(type)
		cadModel.namespaces.add(namespace)
		addCorrespondenceBetween(caliper, namespace)
	}
}

reaction CaliperPistonDiameterChanged {
	after attribute replaced at brakesystem::BrakeCaliper[pistonDiameterInMM]
	call updateCaliperPistonDiameter(affectedEObject)
}

routine updateCaliperPistonDiameter(brakesystem::BrakeCaliper caliper) {
	match {
		val namespace = retrieve cad::Namespace corresponding to caliper
	}
	update {
		val pistonDiameter = namespace.parameters.filter(edu.kit.ipd.sdq.metamodels.cad.NumericParameter).findFirst[name == "Piston Diameter"]
		pistonDiameter.value = caliper.pistonDiameterInMM
	}
}

reaction CaliperTypeChanged {
	after attribute replaced at brakesystem::BrakeCaliper[type]
	call updateCaliperType(affectedEObject)
}

routine updateCaliperType(brakesystem::BrakeCaliper caliper) {
	match {
		val namespace = retrieve cad::Namespace corresponding to caliper
	}
	update {
		val type = namespace.parameters.filter(edu.kit.ipd.sdq.metamodels.cad.StringParameter).findFirst[name == "Caliper Type"]
		type.value = caliper.type
	}
}

reaction BrakeCaliperDeleted {
	after element brakesystem::BrakeCaliper deleted
	call deleteCaliperNamespace(affectedEObject)
}

routine deleteCaliperNamespace(brakesystem::BrakeCaliper caliper) {
	match {
		val namespace = retrieve cad::Namespace corresponding to caliper
	}
	update {
		removeObject(namespace)
		removeCorrespondenceBetween(caliper, namespace)
	}
}
```

File `cad2brakesystem.reactions`:

```
import "http://vitruv.tools/methodologisttemplate/brakesystem" as brakesystem
import "http://sdq.ipd.kit.edu/metamodels/cad" as cad

reactions: cad2brakesystem
in reaction to changes in cad
execute actions in brakesystem

// the case study never edits the CAD model directly; this direction only needs to exist so
// the vsum can be configured bidirectionally. 
reaction NumericParameterChanged {
	after attribute replaced at cad::NumericParameter[value]
	call ignoreCadParameterChange(affectedEObject)
}

routine ignoreCadParameterChange(cad::NumericParameter parameter) {
}
```

## Metrics

For one propagation run (one commit of user edits including everything the CPRs do in response):

- **FCS** (File Change Size): number of distinct model files that contain a changed element.
- **ECS** (Element Change Size): number of distinct model elements affected by at least one
  atomic change (original or consequential).
- **ECOC** (Element Change Operation Count): total number of atomic changes, original plus
  consequential.
- **original**: number of original atomic changes.
- **consequential**: number of consequential atomic changes.
- **PD** (Propagation Depth): length of the longest chain of rule-triggered propagation steps. A
  run in which the user edit triggers CPRs whose changes trigger no further change has depth 1.

For one merge of a branch into the main branch:

- **SCC** (Semantic Conflict Count): number of semantic conflicts. Two branches are in conflict
  on an (element, feature) pair if both changed this feature of this element to different values.
- **CD** (Conflict Density): number of conflicts divided by the number of distinct
  (element, feature) pairs modified on either of the two branches. A value between 0 and 1.

## Initial state

The BrakeSystem model contains

- `sensor1 : ABSSensor` with `lengthInMM = 42.5`, `numberOfPins = 4`
- `caliper1 : BrakeCaliper` with `pistonDiameterInMM = 54.0`, `type = "floating"`
- `disk1 : BrakeDisk` with `diameterInMM = 320.0`, `brakeDiskThicknessInMM = 28.0`, `ventilated = true`

The CAD model is consistent with it: it contains one namespace per brake component with the
parameters that the rules below create.

## Worked examples

The following runs start from the initial state above (each one independently). Their metric
values were measured by the framework.

Example 1. The user changes `disk1.diameterInMM` from 320 to 350.
`{"FCS": 2, "ECS": 2, "ECOC": 2, "original": 1, "consequential": 1, "PD": 1}`

Example 2. The user changes, in one commit, `disk1.diameterInMM` to 350, `disk1.brakeDiskThicknessInMM`
to 32, `disk1.ventilated` to false, and `caliper1.type` to "fixed".
`{"FCS": 2, "ECS": 6, "ECOC": 8, "original": 4, "consequential": 4, "PD": 1}`

Example 3. The user adds a new brake disk `disk2` with `diameterInMM = 310`,
`brakeDiskThicknessInMM = 26`, `ventilated = true`.
`{"FCS": 2, "ECS": 7, "ECOC": 21, "original": 6, "consequential": 15, "PD": 1}`

## Task

Two engineers start from the initial state on two branches.

**Branch A**, one commit:

- add a new brake disk `disk2` with `diameterInMM = 310.0`, `brakeDiskThicknessInMM = 26.0`, `ventilated = false`
- change `caliper1.pistonDiameterInMM` from 54.0 to 58.0
- change `disk1.diameterInMM` from 320.0 to 345.0

**Branch B**, one commit:

- delete `sensor1`
- change `caliper1.type` from "floating" to "fixed"
- change `disk1.diameterInMM` from 320.0 to 300.0
- change `disk1.ventilated` from true to false

Branch A is merged into the main branch first. Then branch B is merged into the main branch.

Estimate the six run metrics for the propagation run of branch A and for the propagation run of
branch B, and the two merge metrics for the merge of branch B.

You may explain your reasoning. End your answer with exactly one JSON object of this form and
nothing after it:

```json
{"branch_a": {"FCS": 0, "ECS": 0, "ECOC": 0, "original": 0, "consequential": 0, "PD": 0},
 "branch_b": {"FCS": 0, "ECS": 0, "ECOC": 0, "original": 0, "consequential": 0, "PD": 0},
 "merge_b": {"SCC": 0, "CD": 0.0}}
```
