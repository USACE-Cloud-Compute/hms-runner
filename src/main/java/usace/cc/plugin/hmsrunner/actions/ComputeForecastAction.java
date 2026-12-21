package usace.cc.plugin.hmsrunner.actions;

import hms.model.Project;
import usace.cc.plugin.api.Action;

public class ComputeForecastAction {
    private Action action;
    public ComputeForecastAction(Action a) {
        this.action = a;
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
        String simulation = attributes.get("simulation")
                .filter(value -> value instanceof String text && !text.isBlank())
                .map(String.class::cast)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Missing or invalid simulation for " + action.getType()));
        String variant = attributes.get("variant")
                .filter(value -> value instanceof String text && !text.isBlank())
                .map(String.class::cast)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Missing or invalid variant for " + action.getType()));
        Project project = Project.open(hmsFilePath);
        try {
            project.computeForecast(simulation, variant);
            System.out.println("Forecast run completed for " + hmsFilePath);
        } finally {
            project.close();
        }
    }
}
