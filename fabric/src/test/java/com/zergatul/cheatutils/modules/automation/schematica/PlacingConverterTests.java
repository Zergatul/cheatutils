package com.zergatul.cheatutils.modules.automation.schematica;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class PlacingConverterTests {

    private static final int WIDTH = 2;
    private static final int HEIGHT = 3;
    private static final int LENGTH = 4;

    @Test
    public void transformationsAreAppliedInListedOrder() {
        String[][] cases = {
                { "Flip X", "Rotate Y +90deg" },
                { "Rotate Y +90deg", "Flip X" },
                { "Rotate X -90deg", "Rotate Z +90deg" },
                { "Rotate Z +90deg", "Flip Y", "Rotate X +90deg" },
                { "Flip Z", "", "Rotate Y -90deg", "Rotate X 180deg" }
        };
        for (String[] transforms : cases) {
            PlacingConverter combined = converter(WIDTH, HEIGHT, LENGTH, transforms);
            for (int x = 0; x < WIDTH; x++) {
                for (int y = 0; y < HEIGHT; y++) {
                    for (int z = 0; z < LENGTH; z++) {
                        BlockPos.MutableBlockPos expected = new BlockPos.MutableBlockPos(x, y, z);
                        int width = WIDTH, height = HEIGHT, length = LENGTH;
                        for (String transform : transforms) {
                            PlacingConverter single = converter(width, height, length, transform);
                            single.convert(expected);
                            width = single.getWidth();
                            height = single.getHeight();
                            length = single.getLength();
                        }

                        BlockPos.MutableBlockPos actual = new BlockPos.MutableBlockPos(x, y, z);
                        combined.convert(actual);
                        String message = String.join(", ", transforms);
                        assertEquals(expected, actual, message);
                        assertEquals(width, combined.getWidth(), message);
                        assertEquals(height, combined.getHeight(), message);
                        assertEquals(length, combined.getLength(), message);
                    }
                }
            }
        }
    }

    private static PlacingConverter converter(int width, int height, int length, String... transforms) {
        PlacingSettings settings = new PlacingSettings();
        settings.transforms = transforms;
        return new PlacingConverter(settings, width, height, length);
    }
}
