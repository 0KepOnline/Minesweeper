package net.scenariopla.minesweeper.agent;

import net.scenariopla.minesweeper.MinesweeperReference;

import java.lang.instrument.Instrumentation;

public final class MinesweeperAgent {
    public static void agentmain(String agentArgs, Instrumentation instrumentation) throws Exception {
        String agentOptions = System.getProperty(MinesweeperReference.PROPERTY_KEY);
        if (agentOptions == null) {
            throw new IllegalStateException("Missing agent settings");
        }
        System.clearProperty(MinesweeperReference.PROPERTY_KEY);

        String[] agentOptionsValues = agentOptions.split(",", -1);
        if (agentOptionsValues.length != 3) {
            throw new IllegalArgumentException("Invalid agent settings");
        }

        GuardState.configure(Integer.parseInt(agentOptionsValues[0]),
                             Integer.parseInt(agentOptionsValues[1]),
                             Integer.parseInt(agentOptionsValues[2]));
        MinesweeperDetours.install(instrumentation);
    }

}
