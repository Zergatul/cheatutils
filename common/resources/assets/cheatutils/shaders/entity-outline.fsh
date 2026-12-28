#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Texture0;

layout(std140) uniform Inputs {
    vec4 OutlineColor;
    vec2 PixelSize;
    float InnerWidth;
    float OuterWidth;
};

layout(location = 0) in vec2 TexCoordinates;

layout(location = 0) out vec4 FragColor;

bool inMask(vec2 uv) {
    return textureLod(Texture0, uv, 0.0).a > 0.5;
}

float outlineCoverage(bool inside, float width) {
    if (width == 0.0) {
        return 0.0;
    }

    // Approximate a disk with an octagon. At 1 px a diagonal-only contact
    // contributes sqrt(2) - 1 instead of a second fully opaque pixel.
    float radius = max(width, 1.0);
    float diagonal = sqrt(2.0) * radius;
    int extent = int(ceil(radius));
    float coverage = 0.0;
    for (int y = -extent; y <= extent; y++) {
        for (int x = -extent; x <= extent; x++) {
            vec2 d = abs(vec2(x, y));
            float weight = 1.0 + min(radius - max(d.x, d.y), diagonal - d.x - d.y);
            if (weight <= coverage || (x == 0 && y == 0)) {
                continue;
            }
            if (inMask(TexCoordinates + vec2(x, y) * PixelSize) != inside) {
                if (weight >= 1.0) {
                    return min(width, 1.0);
                }
                coverage = weight;
            }
        }
    }
    // Subpixel strokes (including each half of a centered 1 px line) fade uniformly.
    return coverage * min(width, 1.0);
}

void main() {
    bool inside = inMask(TexCoordinates);
    float coverage = outlineCoverage(inside, inside ? InnerWidth : OuterWidth);
    FragColor = vec4(OutlineColor.rgb, OutlineColor.a * coverage);
}