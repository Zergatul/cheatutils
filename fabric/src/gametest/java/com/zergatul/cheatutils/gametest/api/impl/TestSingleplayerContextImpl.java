package com.zergatul.cheatutils.gametest.api.impl;

import com.zergatul.cheatutils.gametest.api.context.TestServerConnection;
import com.zergatul.cheatutils.gametest.api.context.TestServerContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.api.world.TestWorldSave;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestClientWorldContext;

final class TestSingleplayerContextImpl implements TestSingleplayerContext {

    private final net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext delegate;
    private final TestWorldSave worldSave;
    private final TestServerContextImpl server;
    private final TestServerConnection connection;

    TestSingleplayerContextImpl(net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext delegate, ClientGameTestContext context) {
        this.delegate = delegate;
        this.worldSave = new TestWorldSaveImpl(delegate.getWorldSave(), context);
        this.server = new TestServerContextImpl(delegate.getServer(), context);
        this.connection = new TestServerConnectionImpl(delegate.getClientWorld(), server, context);
    }

    @Override
    public TestWorldSave getWorldSave() {
        return worldSave;
    }

    @Override
    public TestClientWorldContext getClientWorld() {
        return delegate.getClientWorld();
    }

    @Override
    public TestServerConnection getConnection() {
        return connection;
    }

    @Override
    public TestServerContext getServer() {
        return server;
    }

    @Override
    public void close() {
        delegate.close();
    }
}
