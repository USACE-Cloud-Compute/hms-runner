package usace.cc.plugin.hmsrunner;

import usace.cc.plugin.api.*;
import usace.cc.plugin.api.IOManager.InvalidDataStoreException;

import java.nio.file.Path;
import java.util.Optional;

import usace.cc.plugin.hmsrunner.actions.*;

import hms.Hms;

public class HmsRunner  {
    public static final String PLUGINNAME = "hmsrunner";
    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        System.out.println(PLUGINNAME + " says hello.");
        //check the args are greater than 1
        PluginManager pm;
        try {
            pm = PluginManager.getInstance();
        } catch (InvalidDataStoreException e) {
            e.printStackTrace();
            System.out.println("could not find one of the datastores in payload to register.");
            System.exit(-1);
            return;
        }
        //load payload. 
        Payload mp = pm.getPayload();
        Optional<String> modelName = mp.getAttributes().get("model-name");
        Optional<String> mountDir = mp.getAttributes().get("mount-dir");
        Optional<String> workingDir = mp.getAttributes().get("working-dir");
        try (ModelDirectory model = new ModelDirectory(Path.of("/model"), modelName.orElse(""),
                mountDir.orElse(null), workingDir.orElse(null))) {
            if (model.isInPlace()) {
                System.err.println("WARNING: running in place. Model files may change and retries may differ.");
            } else {
                System.out.println("Running in an isolated working copy.");
            }
            for (DataSource output : mp.getOutputs()) {
                model.declareOutput(output.getName());
            }
            model.copyMountedFiles();
            for (DataSource input : mp.getInputs()) {
                mp.copyFileToLocal(input.getName(), "default", model.file(input.getName()).toString());
            }
            model.recordTemplates();
            runActions(pm, mp, model);
            model.verifyOutputs();
            for (DataSource output : mp.getOutputs()) {
                mp.copyFileToRemote(output.getName(), "default", model.file(output.getName()).toString());
            }
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
            return;
        }
        // HMS 4.13 exits the JVM with status zero here. Finish cleanup first.
        Hms.shutdownEngine();
    }

    private static void runActions(PluginManager pm, Payload mp, ModelDirectory model) throws Exception {
        for (Action a : mp.getActions()){
            // Rewrite only action-local file references. Payload store paths stay unchanged.
            if (a.getAttributes() != null && a.getAttributes().getAttributes() != null) {
                for (String key : new String[] {"project_file", "destination_path"}) {
                    a.getAttributes().getAttributes().computeIfPresent(key,
                            (k, value) -> model.localPath((String) value));
                }
            }
            // Placement transfers and CSV destinations use SDK stores rather than local files.
            if (a.getType().startsWith("dss_to_hdf") || "copy_precip_table".equals(a.getType())) {
                redirectFiles(a.getInputs(), model);
                redirectFiles(a.getOutputs(), model);
            } else if ("dss_to_csv".equals(a.getType())) {
                redirectFiles(a.getInputs(), model);
            }
            pm.log.sendMessage(a.getDescription());
            switch(a.getType()){
                case "compute_forecast":
                    ComputeForecastAction cfa = new ComputeForecastAction(a);
                    cfa.computeAction();
                    break;
                case "compute_simulation":
                    ComputeSimulationAction csa = new ComputeSimulationAction(a);
                    csa.computeAction();
                    break;
                case "compute_simulation_all_placements_given_storm":
                    ComputeSimulationAllPlacementsAction csapa = new ComputeSimulationAllPlacementsAction(a);
                    csapa.computeAction(model.workingPath());
                    break;
                case "dss_to_hdf": 
                    DssToHdfAction da = new DssToHdfAction(a);
                    da.computeAction();
                    break;
                case "dss_to_hdf_tsout": 
                    DssToHdfActionTSOut dat = new DssToHdfActionTSOut(a);
                    dat.computeAction();
                    break;
                case "dss_to_hdf_observations": 
                    DssToHdfObservedFlowsAction dofa = new DssToHdfObservedFlowsAction(a);
                    dofa.computeAction();
                    break;
                case "dss_to_hdf_pool_elevations":
                    DsstoHdfPoolElevationAction dpea = new DsstoHdfPoolElevationAction(a);
                    dpea.computeAction();
                    break;
                case "copy_precip_table":
                    CopyPrecipAction ca = new CopyPrecipAction(a);
                    ca.computeAction();
                    break;
                case "export_excess_precip":
                    ExportExcessPrecipAction ea = new ExportExcessPrecipAction(a);
                    ea.computeAction();
                    break;
                case "dss_to_csv":
                    DssToCsvAction dca = new DssToCsvAction(a);
                    dca.computeAction();
                    break;
                default:
                    throw new IllegalArgumentException("Unknown HMS action: " + a.getType());
            }
        }
    }

    private static void redirectFiles(DataSource[] files, ModelDirectory model) {
        if (files == null) {
            return;
        }
        for (DataSource file : files) {
            if (file.getPaths() != null) {
                file.getPaths().replaceAll((key, path) -> model.localPath(path));
            }
        }
    }
}
