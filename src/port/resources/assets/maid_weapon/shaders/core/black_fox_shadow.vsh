#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ViewProj;
out vec2 uv;
out vec4 ink;
void main() {
    gl_Position = ViewProj * vec4(Position, 1.0);
    uv = UV0;
    ink = Color;
}
