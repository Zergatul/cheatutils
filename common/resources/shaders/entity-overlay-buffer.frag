#version 150

in vec2 TexCoords;

uniform sampler2D EntityTexture;

out vec4 FragColor;

void main() {
    vec4 texColor = texture(EntityTexture, TexCoords);
    if (texColor.a == 0.0) {
        // transparent texels must not clear the mask under layers drawn earlier
        discard;
    }

    FragColor = vec4(1.0, 1.0, 1.0, 1.0);
}