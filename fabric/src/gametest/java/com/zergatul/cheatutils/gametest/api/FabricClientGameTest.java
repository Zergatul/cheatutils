package com.zergatul.cheatutils.gametest.api;

import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.impl.ClientGameTestContextImpl;

/** Register implementations under {@code fabric-client-gametest}, as with the Fabric interface. */
public interface FabricClientGameTest extends net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest {

    void runTest(ClientGameTestContext context);

    @Override
    default void runTest(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext context) {
        runTest(ClientGameTestContextImpl.wrap(context));
    }
}
