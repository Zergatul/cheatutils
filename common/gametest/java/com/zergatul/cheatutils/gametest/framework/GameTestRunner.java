package com.zergatul.cheatutils.gametest.framework;

import com.google.common.base.Throwables;
import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.GlDebug;
import com.zergatul.cheatutils.gametest.mixins.MinecraftLoopAccessor;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs tests from the "cheatutils.gametest.tests" system property one by one, then closes the game.
 * Writes results.json into the game directory, Gradle task fails the build if it has anything except passed tests.
 */
public final class GameTestRunner {

    private static final String PACKAGE = "com.zergatul.cheatutils.gametest.";
    private static final Logger LOGGER = LogManager.getLogger(GameTestRunner.class);

    private static boolean started;

    private final Minecraft mc;
    private final GameLoop loop;
    private final Path optionsPath;
    private final List<Result> results = new ArrayList<>();
    private byte[] defaultOptions;
    private Result current;

    private GameTestRunner(Minecraft mc) {
        this.mc = mc;
        this.loop = new GameLoop(mc);
        this.optionsPath = mc.gameDirectory.toPath().resolve("options.txt");
    }

    /** Called instead of a regular frame. Returns false while the game is still loading. */
    public static boolean tryRun(Minecraft mc) {
        if (started || !mc.isGameLoadFinished() || mc.getOverlay() != null) {
            return false;
        }
        started = true;
        new GameTestRunner(mc).run();
        return true;
    }

    private void run() {
        for (String name : System.getProperty("cheatutils.gametest.tests").split(",")) {
            results.add(new Result(name));
        }
        writeResults();
        Watchdog.start(this::onHang);

        try {
            TestClock.install();
            setDefaultOptions();
            for (Result result : results) {
                current = result;
                LOGGER.info("[{}/{}] {}", results.indexOf(result) + 1, results.size(), result.name);
                long start = System.nanoTime();
                Throwable failure = run(result.name);
                result.seconds = (System.nanoTime() - start) / 1_000_000 / 1000.0;
                result.status = failure == null ? "passed" : "failed";
                if (failure != null) {
                    result.error = Throwables.getStackTraceAsString(failure);
                    LOGGER.error("{} failed", result.name, failure);
                }
                writeResults();
            }
        } catch (Throwable e) {
            // the client cannot return to the title screen, next tests would fail as well
            LOGGER.fatal("Game tests are aborted", e);
        }
        mc.stop();
    }

    private Throwable run(String name) {
        Throwable failure = null;
        try (FileSystem disk = Jimfs.newFileSystem(Configuration.unix())) {
            ServerGate.reset();
            ((MinecraftLoopAccessor) mc).setLevelSource_Test(new LevelStorageSource(
                    disk.getPath("/saves"), disk.getPath("/backups"), mc.directoryValidator(), mc.getFixerUpper()));

            ClientGameTestContext context = new ClientGameTestContext(mc, loop);
            try {
                List<String> messages = GlDebug.getLastOpenGlDebugMessages();
                ClientGameTest test = (ClientGameTest) Class.forName(PACKAGE + name).getConstructor().newInstance();
                test.runTest(context);
                if (mc.level != null) {
                    failure = new AssertionError("Test did not close the world");
                } else if (!GlDebug.getLastOpenGlDebugMessages().equals(messages)) {
                    // default debug verbosity includes only errors
                    failure = new AssertionError("OpenGL errors: " + GlDebug.getLastOpenGlDebugMessages());
                }
            } catch (Throwable e) {
                failure = e;
            }

            ServerGate.reset();
            loop.setFramesPerTick(1);
            context.getInput().releaseAll();
            if (mc.level != null || mc.getSingleplayerServer() != null) {
                TestSingleplayerContext.leave(mc);
            }
            restoreOptions();
            context.restoreSettings(); // some modules handle changes at the end of the next tick
            mc.setScreen(new TitleScreen());
            loop.tick();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return failure;
    }

    /** MixinOptions sets options which are used earlier. */
    private void setDefaultOptions() throws IOException {
        Options options = mc.options;
        options.tutorialStep = TutorialSteps.NONE;
        options.pauseOnLostFocus = false;
        options.enableVsync().set(false);
        options.renderDistance().set(5);
        options.cloudStatus().set(CloudStatus.OFF);
        options.save();
        defaultOptions = Files.readAllBytes(optionsPath);
    }

    private void restoreOptions() throws IOException {
        Files.write(optionsPath, defaultOptions);
        mc.options.load();
    }

    private void onHang(String dump) {
        if (current != null) {
            current.status = "failed";
            current.error = dump;
        }
        writeResults();
    }

    private void writeResults() {
        try {
            Files.writeString(mc.gameDirectory.toPath().resolve("results.json"),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(results));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    static <E extends Throwable> RuntimeException sneakyThrow(Throwable e) throws E {
        throw (E) e;
    }

    @SuppressWarnings("unused") // serialized
    private static final class Result {

        private final String name;
        private volatile String status = "not run";
        private volatile double seconds;
        private volatile String error;

        private Result(String name) {
            this.name = name;
        }
    }
}