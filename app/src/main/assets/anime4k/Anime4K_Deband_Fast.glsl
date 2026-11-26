//!DESC KAnime-Fast-Pre-Deband
//!HOOK MAIN
//!BIND HOOKED

// Lightweight edge-preserving spatial deband + triangular dithering.
// Strips 8-bit sky/gradient banding and subtle compression blocks from web streams
// without blurring crisp anime ink lines (gated by max-channel step threshold).
float ka_hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec4 hook() {
    vec4 center = HOOKED_tex(HOOKED_pos);
    vec2 px = HOOKED_pos * HOOKED_size;

    float h1 = ka_hash12(px);
    float h2 = ka_hash12(px + vec2(37.0, 17.0));
    float angle = h1 * 6.2831853;
    float radius = 3.5 + h2 * 10.5;

    vec2 d1 = vec2(cos(angle), sin(angle)) * radius;
    vec2 d2 = vec2(-d1.y, d1.x);

    vec3 s0 = HOOKED_texOff(d1).rgb;
    vec3 s1 = HOOKED_texOff(-d1).rgb;
    vec3 s2 = HOOKED_texOff(d2).rgb;
    vec3 s3 = HOOKED_texOff(-d2).rgb;

    vec3 avg = 0.25 * (s0 + s1 + s2 + s3);
    vec3 avgDiff = abs(avg - center.rgb);
    vec3 maxStep = max(
        max(abs(s0 - center.rgb), abs(s1 - center.rgb)),
        max(abs(s2 - center.rgb), abs(s3 - center.rgb))
    );

    float avgPeak = max(avgDiff.r, max(avgDiff.g, avgDiff.b));
    float maxPeak = max(maxStep.r, max(maxStep.g, maxStep.b));
    float metric = max(avgPeak, 0.58 * maxPeak);

    // Threshold ~4.5/255: smooth flat bands, keep line art 100% untouched
    float blend = 1.0 - smoothstep(0.008, 0.022, metric);
    vec3 debanded = mix(center.rgb, avg, blend * 0.85);

    // Subtle TPDF dither (<= 0.8 LSB) applied only inside smooth banded zones
    float tpdf = (h1 - h2) * (0.8 / 255.0) * blend;
    return vec4(clamp(debanded + tpdf, 0.0, 1.0), center.a);
}
