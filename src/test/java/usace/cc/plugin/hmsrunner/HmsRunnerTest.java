package usace.cc.plugin.hmsrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.Test;
import usace.cc.plugin.api.Action;
import usace.cc.plugin.api.IOManager.InvalidDataSourceException;
import usace.cc.plugin.api.IOManager.InvalidDataStoreException;
import usace.cc.plugin.hmsrunner.actions.ComputeForecastAction;
import usace.cc.plugin.hmsrunner.actions.ComputeSimulationAction;
import usace.cc.plugin.hmsrunner.actions.ExportExcessPrecipAction;

class HmsRunnerTest {
    @Test
    void configurationErrorsUseCodeTwo() {
        assertEquals(2, HmsRunner.exitCode(new IllegalArgumentException()));
        assertEquals(2, HmsRunner.exitCode(new InvalidDataStoreException("store")));
        assertEquals(2, HmsRunner.exitCode(new InvalidDataSourceException("source")));
    }

    @Test
    void distinguishesInputFailureFromOtherIoErrors() {
        assertEquals(3, HmsRunner.exitCode(new HmsRunner.InputFailure(new IOException())));
        assertEquals(1, HmsRunner.exitCode(new IOException()));
        assertEquals(1, HmsRunner.exitCode(new IllegalStateException()));
    }

    @Test
    void nestedTimeoutTakesPrecedenceOverInputFailure() {
        IOException cause = new IOException(new SocketTimeoutException());
        assertEquals(4, HmsRunner.exitCode(new HmsRunner.InputFailure(cause)));
    }

    @Test
    void missingAttributesFailBeforeOpeningProject() throws IOException {
        Action action = new ObjectMapper().readValue("{\"type\":\"compute_simulation\"}", Action.class);
        assertThrows(IllegalArgumentException.class, new ComputeSimulationAction(action)::computeAction);
    }

    @Test
    void simulationRejectsMissingBlankAndMistypedNames() throws IOException {
        for (String value : new String[]{"null", "\"  \"", "42"}) {
            Action action = new ObjectMapper().readValue("""
                    {"type":"compute_simulation","attributes":{"project_file":"project.hms","simulation":%s}}
                    """.formatted(value), Action.class);
            var error = assertThrows(IllegalArgumentException.class, new ComputeSimulationAction(action)::computeAction);
            assertTrue(error.getMessage().contains("invalid simulation"));
        }
    }

    @Test
    void forecastRequiresVariant() throws IOException {
        Action action = new ObjectMapper().readValue("""
                {"type":"compute_forecast","attributes":{"project_file":"project.hms","simulation":"run"}}
                """, Action.class);
        var error = assertThrows(IllegalArgumentException.class, new ComputeForecastAction(action)::computeAction);
        assertTrue(error.getMessage().contains("variant"));
    }

    @Test
    void exportRequiresDestination() throws IOException {
        Action action = new ObjectMapper().readValue("""
                {"type":"export_excess_precip","attributes":{"project_file":"project.hms","simulation_name":"run"}}
                """, Action.class);
        var error = assertThrows(IllegalArgumentException.class, new ExportExcessPrecipAction(action)::computeAction);
        assertTrue(error.getMessage().contains("destination_path"));
    }
}
