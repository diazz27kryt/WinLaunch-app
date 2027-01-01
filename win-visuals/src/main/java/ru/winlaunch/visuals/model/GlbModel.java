package ru.winlaunch.visuals.model;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reader of binary glTF (.glb) character models: meshes, textures, node and skin animations. Plain Java with no game
 * classes. Files come from the player's downloads, so every size is limited and bad data ends in {@link Bad}.
 */
public final class GlbModel {
    public static final int MAX_BYTES = 32 * 1024 * 1024;
    public static final int MAX_TRIANGLES = 30_000;
    public static final int MAX_NODES = 1024;

    /** The file cannot be used; the message is a short reason code: size, format, heavy, compressed, empty. */
    public static final class Bad extends Exception {
        public Bad(String reason) {
            super(reason);
        }
    }

    /** One textured piece of a mesh. */
    public static final class Part {
        float[] pos, nrm, uv, weights;
        int[] joints, indices;
        int node, skin = -1;
        /** Index in {@link #images}, or -1 for a plain colour. */
        public int image = -1;
        /** ARGB tint of the material. */
        public int color = 0xFFFFFFFF;
    }

    /** A part posed for one moment: three floats per vertex, triangle corner indices and texture coordinates. */
    public record Posed(Part part, float[] pos, float[] nrm, float[] uv, int[] indices) {}

    private static final class Node {
        int[] children = new int[0];
        int parent = -1;
        float[] t = {0, 0, 0}, r = {0, 0, 0, 1}, s = {1, 1, 1};
        float[] matrix;
    }

    private record Channel(int node, int path, float[] times, float[] values, boolean step, int stride, int offset) {}

    public static final class Anim {
        public final String name;
        final List<Channel> channels = new ArrayList<>();
        float length;

        Anim(String name) {
            this.name = name;
        }
    }

    private record Skin(int[] joints, float[][] inverseBind) {}

    private final List<Node> nodes = new ArrayList<>();
    private final List<Part> parts = new ArrayList<>();
    private final List<Skin> skins = new ArrayList<>();
    public final List<Anim> anims = new ArrayList<>();
    /** Encoded PNG or JPEG bytes. */
    public final List<byte[]> images = new ArrayList<>();
    public int triangles;
    /** Lowest point and height of the model in its rest pose, in file units. */
    public float minY, height, centerX, centerZ;

    private GlbModel() {}

    /** Reads a .glb, or the first .glb inside a .zip. */
    public static GlbModel read(byte[] data) throws Bad {
        if (data.length > MAX_BYTES) throw new Bad("size");
        if (data.length > 4 && data[0] == 'P' && data[1] == 'K') data = unzip(data);
        try {
            GlbModel m = new GlbModel();
            m.parse(data);
            return m;
        } catch (Bad e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            throw new Bad("format");
        }
    }

    private static byte[] unzip(byte[] data) throws Bad {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (e.isDirectory() || !e.getName().toLowerCase(Locale.ROOT).endsWith(".glb")) continue;
                byte[] out = in.readNBytes(MAX_BYTES + 1);
                if (out.length > MAX_BYTES) throw new Bad("size");
                return out;
            }
        } catch (IOException e) {
            throw new Bad("format");
        }
        throw new Bad("format");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> obj(Object o) {
        return o == null ? Map.of() : (Map<String, Object>) o;
    }

    private static List<?> list(Object o) {
        return o == null ? List.of() : (List<?>) o;
    }

    private static int num(Map<String, Object> m, String key, int fallback) {
        Object o = m.get(key);
        return o == null ? fallback : ((Number) o).intValue();
    }

    private static void floats(Object o, float[] into) {
        List<?> l = list(o);
        for (int i = 0; i < into.length && i < l.size(); i++) into[i] = ((Number) l.get(i)).floatValue();
    }

    private Map<String, Object> json;
    private ByteBuffer bin;

    private void parse(byte[] data) throws Bad {
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (data.length < 20 || b.getInt(0) != 0x46546C67 || b.getInt(4) != 2) throw new Bad("format");
        int jsonLen = b.getInt(12);
        json = obj(new Json(new String(data, 20, jsonLen, StandardCharsets.UTF_8)).value(0));
        int at = 20 + jsonLen;
        if (at + 8 > data.length) throw new Bad("format");
        bin = ByteBuffer.wrap(data, at + 8, b.getInt(at)).slice().order(ByteOrder.LITTLE_ENDIAN);
        if (!list(json.get("extensionsRequired")).isEmpty()) {
            for (Object ext : list(json.get("extensionsRequired"))) {
                if (!String.valueOf(ext).startsWith("KHR_materials_") && !"KHR_texture_transform".equals(ext)) throw new Bad("compressed");
            }
        }

        List<?> jn = list(json.get("nodes"));
        if (jn.size() > MAX_NODES) throw new Bad("heavy");
        for (Object o : jn) {
            Map<String, Object> m = obj(o);
            Node n = new Node();
            floats(m.get("translation"), n.t);
            floats(m.get("rotation"), n.r);
            floats(m.get("scale"), n.s);
            if (m.get("matrix") != null) {
                float[] c = new float[16];
                floats(m.get("matrix"), c);
                n.matrix = affine(c);
            }
            List<?> ch = list(m.get("children"));
            n.children = new int[ch.size()];
            for (int i = 0; i < ch.size(); i++) n.children[i] = ((Number) ch.get(i)).intValue();
            nodes.add(n);
        }
        for (int i = 0; i < nodes.size(); i++) {
            for (int c : nodes.get(i).children) {
                // a node has one parent; anything else would be a loop
                if (nodes.get(c).parent >= 0 || c == i) throw new Bad("format");
                nodes.get(c).parent = i;
            }
        }

        for (Object o : list(json.get("skins"))) {
            Map<String, Object> m = obj(o);
            List<?> jl = list(m.get("joints"));
            int[] joints = new int[jl.size()];
            for (int i = 0; i < joints.length; i++) joints[i] = ((Number) jl.get(i)).intValue();
            float[][] inv = new float[joints.length][];
            float[] raw = m.get("inverseBindMatrices") == null ? null : accessor(num(m, "inverseBindMatrices", 0));
            for (int i = 0; i < joints.length; i++) {
                inv[i] = raw == null ? identity() : affine(Arrays.copyOfRange(raw, i * 16, i * 16 + 16));
            }
            skins.add(new Skin(joints, inv));
        }

        List<?> meshes = list(json.get("meshes"));
        Map<Integer, Integer> imageIds = new LinkedHashMap<>();
        for (int ni = 0; ni < jn.size(); ni++) {
            Map<String, Object> node = obj(jn.get(ni));
            if (node.get("mesh") == null) continue;
            for (Object po : list(obj(meshes.get(num(node, "mesh", 0))).get("primitives"))) {
                Map<String, Object> p = obj(po);
                if (num(p, "mode", 4) != 4) continue;
                Map<String, Object> at0 = obj(p.get("attributes"));
                if (at0.get("POSITION") == null) continue;
                Part part = new Part();
                part.node = ni;
                part.pos = accessor(num(at0, "POSITION", 0));
                int verts = part.pos.length / 3;
                part.nrm = at0.get("NORMAL") == null ? null : accessor(num(at0, "NORMAL", 0));
                if (p.get("indices") != null) {
                    float[] ix = accessor(num(p, "indices", 0));
                    part.indices = new int[ix.length];
                    for (int i = 0; i < ix.length; i++) {
                        part.indices[i] = (int) ix[i];
                        if (part.indices[i] < 0 || part.indices[i] >= verts) throw new Bad("format");
                    }
                } else {
                    part.indices = new int[verts];
                    for (int i = 0; i < verts; i++) part.indices[i] = i;
                }
                triangles += part.indices.length / 3;
                if (triangles > MAX_TRIANGLES) throw new Bad("heavy");
                if (node.get("skin") != null && at0.get("JOINTS_0") != null && at0.get("WEIGHTS_0") != null) {
                    part.skin = num(node, "skin", 0);
                    float[] j = accessor(num(at0, "JOINTS_0", 0));
                    part.joints = new int[j.length];
                    for (int i = 0; i < j.length; i++) part.joints[i] = (int) j[i];
                    part.weights = accessor(num(at0, "WEIGHTS_0", 0));
                }
                String uvKey = "TEXCOORD_0";
                if (p.get("material") != null) {
                    Map<String, Object> mat = obj(list(json.get("materials")).get(num(p, "material", 0)));
                    Map<String, Object> pbr = obj(mat.get("pbrMetallicRoughness"));
                    if (pbr.isEmpty()) pbr = obj(obj(mat.get("extensions")).get("KHR_materials_pbrSpecularGlossiness"));
                    float[] c = {1, 1, 1, 1};
                    floats(pbr.containsKey("diffuseFactor") ? pbr.get("diffuseFactor") : pbr.get("baseColorFactor"), c);
                    part.color = 0xFF000000 | srgb(c[0]) << 16 | srgb(c[1]) << 8 | srgb(c[2]);
                    Map<String, Object> tex = obj(pbr.containsKey("diffuseTexture") ? pbr.get("diffuseTexture") : pbr.get("baseColorTexture"));
                    if (!tex.isEmpty()) {
                        Map<String, Object> t = obj(list(json.get("textures")).get(num(tex, "index", 0)));
                        int src = num(t, "source", -1);
                        if (src >= 0) part.image = imageIds.computeIfAbsent(src, this::image);
                        uvKey = "TEXCOORD_" + num(tex, "texCoord", 0);
                    }
                }
                part.uv = at0.get(uvKey) == null ? new float[verts * 2] : accessor(num(at0, uvKey, 0));
                parts.add(part);
            }
        }
        if (parts.isEmpty()) throw new Bad("empty");

        for (Object o : list(json.get("animations"))) {
            Map<String, Object> m = obj(o);
            Anim a = new Anim(String.valueOf(m.getOrDefault("name", "")));
            List<?> samplers = list(m.get("samplers"));
            for (Object co : list(m.get("channels"))) {
                Map<String, Object> c = obj(co);
                Map<String, Object> target = obj(c.get("target"));
                int path = switch (String.valueOf(target.get("path"))) {
                    case "translation" -> 0;
                    case "rotation" -> 1;
                    case "scale" -> 2;
                    default -> -1;
                };
                if (path < 0 || target.get("node") == null) continue;
                Map<String, Object> s = obj(samplers.get(num(c, "sampler", 0)));
                float[] times = accessor(num(s, "input", 0));
                float[] values = accessor(num(s, "output", 0));
                String how = String.valueOf(s.getOrDefault("interpolation", "LINEAR"));
                int size = path == 1 ? 4 : 3;
                boolean cubic = how.equals("CUBICSPLINE");
                int stride = cubic ? size * 3 : size;
                if (times.length == 0 || values.length < times.length * stride) continue;
                a.channels.add(new Channel(num(target, "node", 0), path, times, values, how.equals("STEP"), stride, cubic ? size : 0));
                a.length = Math.max(a.length, times[times.length - 1]);
            }
            if (!a.channels.isEmpty()) anims.add(a);
        }

        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, lowY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (Posed p : pose(null, 0f)) {
            for (int i = 0; i < p.pos.length; i += 3) {
                minX = Math.min(minX, p.pos[i]);
                maxX = Math.max(maxX, p.pos[i]);
                lowY = Math.min(lowY, p.pos[i + 1]);
                maxY = Math.max(maxY, p.pos[i + 1]);
                minZ = Math.min(minZ, p.pos[i + 2]);
                maxZ = Math.max(maxZ, p.pos[i + 2]);
            }
        }
        minY = lowY;
        height = maxY - lowY;
        centerX = (minX + maxX) / 2;
        centerZ = (minZ + maxZ) / 2;
        if (!(height > 1e-6f) || Float.isInfinite(height)) throw new Bad("empty");
        json = null;
        bin = null;
    }

    private Integer image(int source) {
        Map<String, Object> im = obj(list(json.get("images")).get(source));
        if (im.get("bufferView") == null) return -1;
        Map<String, Object> view = obj(list(json.get("bufferViews")).get(num(im, "bufferView", 0)));
        byte[] out = new byte[num(view, "byteLength", 0)];
        bin.get(num(view, "byteOffset", 0), out);
        images.add(out);
        return images.size() - 1;
    }

    private static int srgb(float linear) {
        double v = Math.max(0, Math.min(1, linear));
        v = v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - 0.055;
        return (int) Math.round(v * 255);
    }

    private float[] accessor(int index) {
        Map<String, Object> a = obj(list(json.get("accessors")).get(index));
        if (a.get("sparse") != null || a.get("bufferView") == null) throw new IllegalStateException("sparse");
        Map<String, Object> view = obj(list(json.get("bufferViews")).get(num(a, "bufferView", 0)));
        int type = num(a, "componentType", 5126);
        int size = switch (type) {
            case 5120, 5121 -> 1;
            case 5122, 5123 -> 2;
            default -> 4;
        };
        int comps = switch (String.valueOf(a.get("type"))) {
            case "SCALAR" -> 1;
            case "VEC2" -> 2;
            case "VEC3" -> 3;
            case "VEC4" -> 4;
            case "MAT4" -> 16;
            default -> throw new IllegalStateException("type");
        };
        int count = num(a, "count", 0);
        if (count < 0 || (long) count * comps > 2_000_000) throw new IllegalStateException("big");
        boolean norm = Boolean.TRUE.equals(a.get("normalized"));
        int stride = num(view, "byteStride", size * comps);
        int start = num(view, "byteOffset", 0) + num(a, "byteOffset", 0);
        float[] out = new float[count * comps];
        for (int i = 0; i < count; i++) {
            for (int c = 0; c < comps; c++) {
                int at = start + i * stride + c * size;
                out[i * comps + c] = switch (type) {
                    case 5126 -> bin.getFloat(at);
                    case 5125 -> (float) (bin.getInt(at) & 0xFFFFFFFFL);
                    case 5123 -> (bin.getShort(at) & 0xFFFF) / (norm ? 65535f : 1f);
                    case 5122 -> bin.getShort(at) / (norm ? 32767f : 1f);
                    case 5121 -> (bin.get(at) & 0xFF) / (norm ? 255f : 1f);
                    default -> bin.get(at) / (norm ? 127f : 1f);
                };
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ posing

    /** The first animation whose name contains one of the words, or null. Earlier words win. */
    public Anim find(String... words) {
        for (String w : words) {
            for (Anim a : anims) if (a.name.toLowerCase(Locale.ROOT).contains(w)) return a;
        }
        return null;
    }

    /** All parts posed at {@code seconds} of the animation (which loops); null is the rest pose. */
    public List<Posed> pose(Anim anim, float seconds) {
        int n = nodes.size();
        float[][] t = new float[n][], r = new float[n][], s = new float[n][];
        for (int i = 0; i < n; i++) {
            Node node = nodes.get(i);
            t[i] = node.t;
            r[i] = node.r;
            s[i] = node.s;
        }
        if (anim != null && anim.length > 0) {
            float time = seconds % anim.length;
            for (Channel c : anim.channels) {
                float[] v = sample(c, time);
                (c.path == 0 ? t : c.path == 1 ? r : s)[c.node] = v;
            }
        }
        float[][] global = new float[n][];
        for (int i = 0; i < n; i++) {
            if (nodes.get(i).parent < 0) walk(i, null, t, r, s, global);
        }
        List<Posed> out = new ArrayList<>(parts.size());
        for (Part p : parts) {
            float[] pos = new float[p.pos.length];
            float[] nrm = new float[p.pos.length];
            float[][] joints = null;
            if (p.skin >= 0) {
                Skin skin = skins.get(p.skin);
                joints = new float[skin.joints.length][];
                for (int j = 0; j < joints.length; j++) joints[j] = mul(global[skin.joints[j]], skin.inverseBind[j]);
            }
            float[] m = new float[12];
            for (int v = 0; v < p.pos.length / 3; v++) {
                float[] use;
                if (joints == null) {
                    use = global[p.node];
                } else {
                    Arrays.fill(m, 0f);
                    for (int k = 0; k < 4; k++) {
                        float w = p.weights[v * 4 + k];
                        if (w == 0f) continue;
                        float[] jm = joints[p.joints[v * 4 + k]];
                        for (int e = 0; e < 12; e++) m[e] += jm[e] * w;
                    }
                    use = m;
                }
                float x = p.pos[v * 3], y = p.pos[v * 3 + 1], z = p.pos[v * 3 + 2];
                pos[v * 3] = use[0] * x + use[1] * y + use[2] * z + use[3];
                pos[v * 3 + 1] = use[4] * x + use[5] * y + use[6] * z + use[7];
                pos[v * 3 + 2] = use[8] * x + use[9] * y + use[10] * z + use[11];
                float a = 0, b = 1, c = 0;
                if (p.nrm != null) {
                    a = p.nrm[v * 3];
                    b = p.nrm[v * 3 + 1];
                    c = p.nrm[v * 3 + 2];
                }
                float nx = use[0] * a + use[1] * b + use[2] * c;
                float ny = use[4] * a + use[5] * b + use[6] * c;
                float nz = use[8] * a + use[9] * b + use[10] * c;
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1e-6f) len = 1f;
                nrm[v * 3] = nx / len;
                nrm[v * 3 + 1] = ny / len;
                nrm[v * 3 + 2] = nz / len;
            }
            out.add(new Posed(p, pos, nrm, p.uv, p.indices));
        }
        return out;
    }

    private void walk(int i, float[] parent, float[][] t, float[][] r, float[][] s, float[][] global) {
        Node node = nodes.get(i);
        float[] local = node.matrix != null ? node.matrix : compose(t[i], r[i], s[i]);
        global[i] = parent == null ? local : mul(parent, local);
        for (int c : node.children) walk(c, global[i], t, r, s, global);
    }

    private static float[] sample(Channel c, float time) {
        float[] times = c.times;
        int size = c.path == 1 ? 4 : 3;
        int hi = Arrays.binarySearch(times, time);
        if (hi < 0) hi = -hi - 1;
        int lo = Math.max(0, Math.min(hi - 1, times.length - 1));
        hi = Math.min(hi, times.length - 1);
        float span = times[hi] - times[lo];
        float k = c.step || span <= 0 ? 0f : Math.max(0f, Math.min(1f, (time - times[lo]) / span));
        float[] out = new float[size];
        int a = lo * c.stride + c.offset, b = hi * c.stride + c.offset;
        float sign = 1f;
        if (c.path == 1) {
            float dot = 0;
            for (int i = 0; i < 4; i++) dot += c.values[a + i] * c.values[b + i];
            if (dot < 0) sign = -1f;
        }
        for (int i = 0; i < size; i++) out[i] = c.values[a + i] * (1 - k) + c.values[b + i] * sign * k;
        if (c.path == 1) {
            float len = (float) Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2] + out[3] * out[3]);
            if (len > 1e-6f) for (int i = 0; i < 4; i++) out[i] /= len;
        }
        return out;
    }

    // 3x4 row-major affine matrices

    private static float[] identity() {
        return new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
    }

    /** From a column-major 4x4 as the file stores it. */
    private static float[] affine(float[] c) {
        return new float[] {c[0], c[4], c[8], c[12], c[1], c[5], c[9], c[13], c[2], c[6], c[10], c[14]};
    }

    private static float[] compose(float[] t, float[] q, float[] s) {
        float x = q[0], y = q[1], z = q[2], w = q[3];
        return new float[] {
            (1 - 2 * (y * y + z * z)) * s[0], 2 * (x * y - z * w) * s[1], 2 * (x * z + y * w) * s[2], t[0],
            2 * (x * y + z * w) * s[0], (1 - 2 * (x * x + z * z)) * s[1], 2 * (y * z - x * w) * s[2], t[1],
            2 * (x * z - y * w) * s[0], 2 * (y * z + x * w) * s[1], (1 - 2 * (x * x + y * y)) * s[2], t[2]};
    }

    private static float[] mul(float[] a, float[] b) {
        float[] o = new float[12];
        for (int row = 0; row < 3; row++) {
            int r = row * 4;
            for (int col = 0; col < 4; col++) o[r + col] = a[r] * b[col] + a[r + 1] * b[4 + col] + a[r + 2] * b[8 + col];
            o[r + 3] += a[r + 3];
        }
        return o;
    }

    /** A small JSON reader: maps, lists, strings, doubles, booleans and null. */
    private static final class Json {
        private final String s;
        private int i;

        Json(String s) {
            this.s = s;
        }

        private void skip() {
            while (i < s.length() && s.charAt(i) <= ' ') i++;
        }

        private boolean eat(char c) {
            skip();
            if (i < s.length() && s.charAt(i) == c) {
                i++;
                return true;
            }
            return false;
        }

        Object value(int depth) {
            if (depth > 64) throw new IllegalStateException("deep");
            skip();
            char c = s.charAt(i);
            if (c == '{') {
                i++;
                Map<String, Object> m = new LinkedHashMap<>();
                while (!eat('}')) {
                    String key = (String) value(depth + 1);
                    if (!eat(':')) throw new IllegalStateException("json");
                    m.put(key, value(depth + 1));
                    eat(',');
                }
                return m;
            }
            if (c == '[') {
                i++;
                List<Object> l = new ArrayList<>();
                while (!eat(']')) {
                    l.add(value(depth + 1));
                    eat(',');
                }
                return l;
            }
            if (c == '"') {
                i++;
                StringBuilder b = new StringBuilder();
                for (char ch; (ch = s.charAt(i++)) != '"'; ) {
                    if (ch == '\\') {
                        char e = s.charAt(i++);
                        switch (e) {
                            case 'n' -> b.append('\n');
                            case 't' -> b.append('\t');
                            case 'r' -> b.append('\r');
                            case 'b' -> b.append('\b');
                            case 'f' -> b.append('\f');
                            case 'u' -> {
                                b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                                i += 4;
                            }
                            default -> b.append(e);
                        }
                    } else {
                        b.append(ch);
                    }
                }
                return b.toString();
            }
            if (s.startsWith("true", i)) {
                i += 4;
                return Boolean.TRUE;
            }
            if (s.startsWith("false", i)) {
                i += 5;
                return Boolean.FALSE;
            }
            if (s.startsWith("null", i)) {
                i += 4;
                return null;
            }
            int start = i;
            while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
            return Double.parseDouble(s.substring(start, i));
        }
    }
}
