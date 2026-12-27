package com.zergatul.cheatutils.gametest.framework;

/**
 * Class name must end with "GameTest", tests are discovered by file name (see common/gametest.gradle).
 * Runs on the client thread. Time stands still, for client and server, until the test asks for a tick.
 */
public interface ClientGameTest {
    void runTest(ClientGameTestContext context);
}