package usace.cc.plugin.hmsrunner.actions;

import java.util.Optional;

import hms.model.Project;
import usace.cc.plugin.api.Action;

public class ComputeSimulationAction {
    private Action action;
    public ComputeSimulationAction(Action a) {
        this.action = a;
    }
    public void computeAction(){
        Optional<String> hmsFilePathResult = action.getAttributes().get("project_file");
        if(!hmsFilePathResult.isPresent()){
            throw new IllegalArgumentException("Missing project_file for compute_simulation");
        }
        Optional<String> simulationName =  action.getAttributes().get("simulation");
        if(!simulationName.isPresent()){
            throw new IllegalArgumentException("Missing simulation for compute_simulation");
        }
        String hmsFilePath = hmsFilePathResult.get();
        System.out.println("opening project " + hmsFilePath);
        Project project = Project.open(hmsFilePath);
        try {
            System.out.println("preparing to run Simulation " + simulationName.get());
            project.computeRun(simulationName.get());
            System.out.println("Simulation run completed for " + hmsFilePath);
        } finally {
            project.close();
        }
    }
}
