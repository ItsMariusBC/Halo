// Full-screen quad of the grain pass of the music block. three.js draws it with an
// orthographic camera that leaves positions unchanged, hence no matrix.

attribute vec3 position;
attribute vec2 uv;

varying vec2 vUV;
varying vec3 vPosition;

void main() {
    vUV = uv;
    vPosition = position;

    gl_Position = vec4(position, 1.0);
}
