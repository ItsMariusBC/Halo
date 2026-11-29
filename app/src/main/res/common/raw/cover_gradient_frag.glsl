// Background of the music block, after the one of iLoveMusic (github.com/ItsMariusBC/iLoveMusic),
// itself the mesh gradient of shadergradient 1.3.5 (MIT License).
// Only an ambient light shines on the original mesh, so its lighting comes down to a factor.

precision highp float;

uniform vec3 uColor1;
uniform vec3 uColor2;
uniform vec3 uColor3;

// Ambient light of intensity 1.2 * PI through the Lambert BRDF (1 / PI), on a material of
// metalness 0.2 whose diffuse colour is therefore 0.8 of its base colour
uniform float uLight;

varying vec3 vPos;

void main() {
  vec3 diffuseColor = mix(mix(uColor1, uColor2, smoothstep(-3.0, 3.0, vPos.x)), uColor3, vPos.z);

  gl_FragColor = vec4(diffuseColor * uLight, 1.0);
}
