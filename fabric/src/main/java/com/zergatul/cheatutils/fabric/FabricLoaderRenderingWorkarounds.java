package com.zergatul.cheatutils.fabric;

import com.zergatul.cheatutils.common.LoaderRenderingWorkarounds;
import com.zergatul.cheatutils.modules.esp.block.web.BlockModelWebApi;
import com.zergatul.cheatutils.modules.esp.block.web.BlockModelWebApi.Quad;
import com.zergatul.cheatutils.modules.esp.block.web.BlockModelWebApi.Vertex;
import com.zergatul.cheatutils.utils.ColorUtils;
import net.fabricmc.fabric.api.client.renderer.v1.render.submit.ExtendedBlockModelSubmit;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Vector3f;

import java.util.List;

public final class FabricLoaderRenderingWorkarounds implements LoaderRenderingWorkarounds {

    public static final LoaderRenderingWorkarounds INSTANCE = new FabricLoaderRenderingWorkarounds();

    private FabricLoaderRenderingWorkarounds() {}

    @Override
    public void extractQuads(SubmitNode submission, List<Quad> output) {
        if (!(submission instanceof ExtendedBlockModelSubmit blockModel)) {
            return;
        }

        BlockModelWebApi.extractBlockModelQuads(blockModel.modelParts(), blockModel.tintLayers(), blockModel.tintColor(), output);
        if (blockModel.mesh() == null) {
            return;
        }

        String location = TextureAtlas.LOCATION_BLOCKS.toString();
        blockModel.mesh().forEach(quad -> {
            int tintColor = BlockModelWebApi.getBlockModelQuadColor(quad.tintIndex(), blockModel.tintLayers(), blockModel.tintColor());
            Vertex[] vertices = new Vertex[4];
            Vector3f position = new Vector3f();
            for (int i = 0; i < vertices.length; i++) {
                blockModel.pose().pose().transformPosition(quad.x(i), quad.y(i), quad.z(i), position);
                vertices[i] = new Vertex(
                        position.x(), position.y(), position.z(),
                        ColorUtils.Int.multiply(quad.color(i), tintColor),
                        quad.u(i), quad.v(i));
            }
            output.add(new Quad(location, vertices[0], vertices[1], vertices[2], vertices[3]));
        });
    }
}