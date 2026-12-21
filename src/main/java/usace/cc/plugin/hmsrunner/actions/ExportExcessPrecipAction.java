package usace.cc.plugin.hmsrunner.actions;

import usace.cc.plugin.api.Action;

import java.util.HashSet;
import java.util.Set;

import hms.model.Project;
import hms.model.data.SpatialVariableType;
import hms.model.project.ComputeSpecification;
public class ExportExcessPrecipAction {
    private Action action;
    public ExportExcessPrecipAction(Action a) {
        action = a;
    }
    public void computeAction() {
        var attributes = action.getAttributes();
        if (attributes == null || attributes.getAttributes() == null) {
            throw new IllegalArgumentException("Missing attributes for " + action.getType());
        }
        String hmsFilePath = attributes.get("project_file")
                .filter(value -> value instanceof String text && !text.isBlank())
                .map(String.class::cast)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Missing or invalid project_file for " + action.getType()));
        String simulation = attributes.get("simulation_name")
                .filter(value -> value instanceof String text && !text.isBlank())
                .map(String.class::cast)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Missing or invalid simulation_name for " + action.getType()));
        String destination = attributes.get("destination_path")
                .filter(value -> value instanceof String text && !text.isBlank())
                .map(String.class::cast)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Missing or invalid destination_path for " + action.getType()));
        Project project = Project.open(hmsFilePath);
        try {
            ComputeSpecification spec = project.getComputeSpecification(simulation);
            Set<SpatialVariableType> variables = new HashSet<>();
            variables.add(SpatialVariableType.INC_EXCESS);
            spec.exportSpatialResults(destination, variables);
        } finally {
            project.close();
        }
    }
}
