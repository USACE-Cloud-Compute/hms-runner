package usace.cc.plugin.hmsrunner;

import usace.cc.plugin.api.*;
import usace.cc.plugin.api.IOManager.InvalidDataStoreException;

import java.nio.file.Path;
import java.util.Optional;

import usace.cc.plugin.hmsrunner.actions.*;

import hms.Hms;

public class HmsRunner  {
    public static final String PLUGINNAME = "hmsrunner";
    public static void main(String[] args) {
        try {
            run();
        } catch (Exception failure) {
            int code = exitCode(failure);
            System.err.printf("HMS Runner failed (%s), exit code %d%n",
                    failure.getClass().getSimpleName(), code);
            System.exit(code);
            return;
        }
        // HMS 4.13 exits the JVM with status zero here. Finish cleanup first.
        Hms.shutdownEngine();
    }

    static int exitCode(Exception failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.net.SocketTimeoutException) {
                return 4;
            }
        }
        if (failure instanceof InvalidDataStoreException || failure instanceof IOManager.InvalidDataSourceException
                || failure instanceof IllegalArgumentException) {
            return 2;
        }
        return failure instanceof InputFailure ? 3 : 1;
    }

    static final class InputFailure extends Exception {
        InputFailure(Exception cause) {
            super(cause);
        }
    }

    private static void run() throws Exception {
        PluginManager pm = PluginManager.getInstance();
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
                String local = model.file(input.getName()).toString();
                try {
                    mp.copyFileToLocal(input.getName(), "default", local);
                } catch (java.io.IOException | DataStore.DataStoreException e) {
                    throw new InputFailure(e);
                }
            }
            model.recordTemplates();
            runActions(pm, mp, model);
            model.verifyOutputs();
            for (DataSource output : mp.getOutputs()) {
                if (mp.getStoreSession(output.getStoreName()).isEmpty()) {
                    throw new IllegalArgumentException("Missing output store");
                }
                mp.copyFileToRemote(output.getName(), "default", model.file(output.getName()).toString());
            }
        }
    }

    private static void runActions(PluginManager pm, Payload mp, ModelDirectory model) throws Exception {
        for (Action a : mp.getActions()){
            if (a == null || a.getType() == null) {
                throw new IllegalArgumentException("Missing action type");
            }
            // Rewrite only action-local file references. Payload store paths stay unchanged.
            if (a.getAttributes() != null && a.getAttributes().getAttributes() != null) {
                for (String key : new String[] {"project_file", "destination_path"}) {
                    a.getAttributes().getAttributes().computeIfPresent(key,
                            (k, value) -> model.localPath(requireString(value, key)));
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

    private static String requireString(Object value, String key) {
        if (!(value instanceof String) || ((String) value).isBlank()) {
            throw new IllegalArgumentException("Expected a nonempty string for " + key);
        }
        return (String) value;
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
