package io.github.intelligent_storage.rebooxable.format;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads BOOX handwriting: stroke point files, pen style (shape) archives and
 * page models, and assembles one page's strokes ready to draw.
 *
 * Ported from the MIT-licensed obsidian-boox-cloud-sync plugin
 * (src/handwriting.ts) by Ahmed Mrabet.
 *
 * On the tablet a notebook's files live in:
 *   .ksync/document/&lt;noteId&gt;/shape/*.zip            pen styles, one archive per revision
 *   .ksync/document/&lt;noteId&gt;/pageModel/pb/&lt;pageId&gt;  page size and which layers it uses
 *   .ksync/document/&lt;noteId&gt;/virtual/page/pb/*       infinite-canvas tile positions
 *   .ksync/point/&lt;noteId&gt;/&lt;layerDir&gt;/*#points       stroke points
 */
public final class BooxNotePages {
    private BooxNotePages() {}

    public static final float DEFAULT_WIDTH = 1860f, DEFAULT_HEIGHT = 2480f;

    public static final class Point {
        public float x, y;
        public final int pressure;
        public Point(float x, float y, int pressure) { this.x = x; this.y = y; this.pressure = pressure; }
    }

    public static final class Stroke {
        public final String id;
        public final List<Point> points;
        public Stroke(String id, List<Point> points) { this.id = id; this.points = points; }
    }

    public static final class Style {
        public int color = 0xff000000;
        public float thickness = 1f;
        public int pen = 0;
        public double[] matrix;
        public boolean reference = false;
        public long modified = 0;
        public long status = 0;
    }

    public static final class Page {
        public float width, height;
        public final List<Stroke> strokes = new ArrayList<>();
        public final Map<String, Style> styles = new HashMap<>();
        public boolean isEmpty() { return strokes.isEmpty(); }
    }

    /** Reads raw bytes of a file; lets the Android side and tests supply data differently. */
    public interface FileSource { byte[] read(String path) throws IOException; }

    /** The files of one notebook on the tablet, as file name -> full path. */
    public static final class NoteFiles {
        public final Map<String, String> points = new HashMap<>();    // point/<layerDir>/<name>
        public final Map<String, String> shapes = new HashMap<>();    // document/<id>/shape/<name>
        public final Map<String, String> pageModels = new HashMap<>(); // document/<id>/pageModel/pb/<pageId>
        public final Map<String, String> virtual = new HashMap<>();   // document/<id>/virtual/page/pb/<name>
        /** Newest modification time of any file, used to know when a thumbnail is stale. */
        public long newestModified = 0;
    }

    // ---------------------------------------------------------------- page order

    /**
     * The notebook's pages in device order.
     * @param pageNameList the note record's pageNameList.pageNameList (may be empty)
     * @param activeScene  the note record's activeScene (4 = infinite canvas), or -1
     */
    public static List<String> pageOrder(NoteFiles files, List<String> pageNameList, long activeScene) {
        List<String> pnl = pageNameList == null ? new ArrayList<>() : pageNameList;
        List<String> pids = new ArrayList<>(files.pageModels.keySet());
        Set<String> withPoints = new LinkedHashSet<>();
        for (String name : files.points.keySet()) withPoints.add(layer(name));
        boolean anyListedHasModel = false;
        for (String p : pnl) if (pids.contains(p)) { anyListedHasModel = true; break; }
        List<String> pages = new ArrayList<>();
        if (!pnl.isEmpty() && activeScene != 4 && !anyListedHasModel) {
            for (String p : pnl) if (withPoints.contains(p)) pages.add(p);
        } else {
            pids.sort(Comparator.<String>comparingInt(p -> pnl.contains(p) ? pnl.indexOf(p) : Integer.MAX_VALUE)
                    .thenComparing(Comparator.naturalOrder()));
            pages.addAll(pids);
        }
        if (pages.isEmpty() && !withPoints.isEmpty()) pages.addAll(withPoints);
        return pages;
    }

    // ---------------------------------------------------------------- page assembly

    /** Assembles the strokes of one page. Returns an empty page if it has no ink. */
    public static Page preparePage(NoteFiles files, String page, FileSource source) throws IOException {
        Page out = new Page();
        out.width = DEFAULT_WIDTH;
        out.height = DEFAULT_HEIGHT;
        boolean composite = false;

        Set<String> layers = new LinkedHashSet<>();
        for (String n : files.points.keySet()) layers.add(layer(n));
        for (String n : files.shapes.keySet()) layers.add(layer(n));

        Set<String> selected = new LinkedHashSet<>();
        selected.add(page);
        String pmPath = files.pageModels.get(page);
        if (pmPath != null) {
            byte[] data = source.read(pmPath);
            String content = new String(data, StandardCharsets.ISO_8859_1);
            selected.clear();
            for (String l : layers) if (!l.isEmpty() && content.contains(l)) selected.add(l);
            if (!files.virtual.isEmpty()) composite = true;
            else {
                float[] wh = parseBounds(data);
                out.width = wh[0];
                out.height = wh[1];
            }
        } else if (!layers.contains(page)) {
            return out;
        }

        Map<String, double[]> rects = new HashMap<>();
        if (composite || pmPath == null) {
            List<String> virtualNames = new ArrayList<>(files.virtual.keySet());
            virtualNames.sort(Comparator.naturalOrder());
            for (String v : virtualNames) rects.putAll(tileRects(source.read(files.virtual.get(v))));
        }
        if (pmPath == null && rects.containsKey(page)) {
            double[] r = rects.get(page);
            out.width = (float) (r[2] - r[0]);
            out.height = (float) (r[3] - r[1]);
        }

        List<String> shapeNames = new ArrayList<>();
        for (String n : files.shapes.keySet()) if (selected.contains(layer(n)) && n.endsWith(".zip")) shapeNames.add(n);
        shapeNames.sort(Comparator.comparingLong(BooxNotePages::timestamp));
        for (String n : shapeNames) {
            for (Map.Entry<String, Style> e : parseShapes(source.read(files.shapes.get(n))).entrySet()) {
                Style old = out.styles.get(e.getKey());
                if (old == null || e.getValue().modified >= old.modified) out.styles.put(e.getKey(), e.getValue());
            }
        }

        List<String> pointNames = new ArrayList<>();
        for (String n : files.points.keySet()) if (selected.contains(layer(n)) && n.endsWith("#points")) pointNames.add(n);
        pointNames.sort(Comparator.naturalOrder());
        for (String n : pointNames) {
            double[] r = composite ? rects.get(layer(n)) : null;
            for (Stroke s : parsePoints(source.read(files.points.get(n)))) {
                Style style = out.styles.get(s.id);
                if (style != null && (style.reference || style.status != 0)) continue;
                double[] m = style != null ? style.matrix : null;
                List<Point> pts = new ArrayList<>(s.points.size());
                for (Point p : s.points) {
                    double x = m != null ? m[0] * p.x + m[1] * p.y + m[2] : p.x;
                    double y = m != null ? m[3] * p.x + m[4] * p.y + m[5] : p.y;
                    if (r != null) { x += r[0]; y += r[1]; }
                    pts.add(new Point((float) x, (float) y, p.pressure));
                }
                out.strokes.add(new Stroke(s.id, pts));
            }
        }
        if (out.strokes.isEmpty()) return out;

        if (composite) {
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (Stroke s : out.strokes) for (Point p : s.points) {
                minX = Math.min(minX, p.x); minY = Math.min(minY, p.y);
                maxX = Math.max(maxX, p.x); maxY = Math.max(maxY, p.y);
            }
            for (Stroke s : out.strokes) for (Point p : s.points) { p.x -= minX - 60; p.y -= minY - 60; }
            out.width = maxX - minX + 120;
            out.height = maxY - minY + 120;
        }
        if (!(out.width > 0 && out.height > 0) || Float.isInfinite(out.width + out.height)) {
            out.width = DEFAULT_WIDTH;
            out.height = DEFAULT_HEIGHT;
        }
        for (Style s : out.styles.values()) {
            if (s.matrix != null) {
                double[] m = s.matrix;
                double factor = Math.sqrt(Math.abs(m[0] * m[4] - m[1] * m[3]));
                if (factor > 0) s.thickness *= (float) factor;
            }
        }
        return out;
    }

    /** Layer (page) id of a point or shape file name: the part before the first '#'. */
    public static String layer(String fileName) {
        int hash = fileName.indexOf('#');
        return hash < 0 ? fileName : fileName.substring(0, hash);
    }

    static long timestamp(String fileName) {
        String last = fileName.substring(fileName.lastIndexOf('#') + 1);
        int dot = last.indexOf('.');
        if (dot >= 0) last = last.substring(0, dot);
        try { return Long.parseLong(last); } catch (NumberFormatException e) { return 0; }
    }

    // ---------------------------------------------------------------- file formats

    /** Stroke points: big-endian records with an index of 44-byte entries at the end of the file. */
    public static List<Stroke> parsePoints(byte[] b) {
        if (b.length < 80) throw new IllegalArgumentException("Truncated BOOX stroke file: " + b.length + " bytes.");
        ByteBuffer view = ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN);
        long index = view.getInt(b.length - 4) & 0xffffffffL;
        if (index < 76 || index > b.length - 4 || (b.length - 4 - index) % 44 != 0)
            throw new IllegalArgumentException("BOOX stroke file has an invalid index offset.");
        List<Stroke> strokes = new ArrayList<>();
        for (int i = (int) index; i + 44 <= b.length - 4; i += 44) {
            String id = cString(b, i, 36);
            long off = view.getInt(i + 36) & 0xffffffffL;
            long size = view.getInt(i + 40) & 0xffffffffL;
            if (off < 76 || off + size > index) throw new IllegalArgumentException("BOOX stroke points outside its file.");
            if (size % 16 == 4 && view.getInt((int) off) == 0) { off += 4; size -= 4; }
            if (size % 16 != 0) throw new IllegalArgumentException("Truncated BOOX stroke.");
            List<Point> points = new ArrayList<>();
            for (long p = off; p < off + size; p += 16) {
                float x = view.getFloat((int) p), y = view.getFloat((int) p + 4);
                if (!Float.isFinite(x) || !Float.isFinite(y)) throw new IllegalArgumentException("Non-numeric point.");
                points.add(new Point(x, y, view.getShort((int) p + 10) & 0xffff));
            }
            if (!points.isEmpty()) strokes.add(new Stroke(id, points));
        }
        return strokes;
    }

    /** A protobuf field: number, wire type and either a Long or a byte[]. */
    public static final class Field {
        public final int number, wire;
        public final Object value;
        Field(int number, int wire, Object value) { this.number = number; this.wire = wire; this.value = value; }
    }

    public static List<Field> protobuf(byte[] b) {
        List<Field> out = new ArrayList<>();
        int[] i = {0};
        while (i[0] < b.length) {
            long tag = varint(b, i);
            int field = (int) (tag >>> 3), wire = (int) (tag & 7);
            if (field == 0) throw new IllegalArgumentException("Malformed BOOX protobuf data.");
            Object value;
            if (wire == 0) value = varint(b, i);
            else {
                long length = wire == 2 ? varint(b, i) : wire == 5 ? 4 : wire == 1 ? 8 : -1;
                if (length < 0 || i[0] + length > b.length) throw new IllegalArgumentException("Malformed BOOX protobuf data.");
                byte[] v = new byte[(int) length];
                System.arraycopy(b, i[0], v, 0, (int) length);
                i[0] += (int) length;
                value = v;
            }
            out.add(new Field(field, wire, value));
        }
        return out;
    }

    private static long varint(byte[] b, int[] i) {
        long value = 0;
        int shift = 0;
        for (int n = 0; n < 10 && i[0] < b.length; n++) {
            int c = b[i[0]++] & 0xff;
            value |= (long) (c & 127) << shift;
            if ((c & 128) == 0) return value;
            shift += 7;
        }
        throw new IllegalArgumentException("Malformed BOOX protobuf data: unterminated integer.");
    }

    /** Pen styles: a zip of protobuf files, one message per stroke. */
    public static Map<String, Style> parseShapes(byte[] zip) throws IOException {
        Map<String, Style> out = new HashMap<>();
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            boolean any = false;
            while ((entry = zin.getNextEntry()) != null) {
                any = true;
                if (entry.isDirectory()) continue;
                byte[] data = readAll(zin);
                for (Field f : protobuf(data)) {
                    if (f.number != 1 || f.wire != 2) continue;
                    String id = "";
                    Style s = new Style();
                    for (Field g : protobuf((byte[]) f.value)) {
                        if (g.number == 1 && g.value instanceof byte[]) id = cString((byte[]) g.value, 0, ((byte[]) g.value).length);
                        if (g.number == 3 && g.value instanceof Long) s.modified = (Long) g.value;
                        if (g.number == 4 && g.value instanceof Long) s.color = (int) (long) (Long) g.value;
                        if (g.number == 5 && g.wire == 5) s.thickness = ByteBuffer.wrap((byte[]) g.value).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                        if (g.number == 8 && g.value instanceof byte[]) {
                            double[] m = Json.numberArray(text((byte[]) g.value), "values");
                            if (m != null && m.length == 9) s.matrix = m;
                        }
                        if (g.number == 12 && g.value instanceof Long) s.pen = (int) (long) (Long) g.value;
                        if (g.number == 15 && g.value instanceof Long) s.status = (Long) g.value;
                        if (g.number == 25 && g.value instanceof byte[]) s.reference = text((byte[]) g.value).contains("\"shapeReferenceBean\"");
                    }
                    if (!Float.isFinite(s.thickness) || s.thickness < 0) s.thickness = 1f;
                    if (!id.isEmpty()) out.put(id, s);
                }
            }
            if (!any) throw new IOException("Not a BOOX pen style archive.");
        }
        return out;
    }

    /** Page size from a page model: field 7 holds JSON with left/top/right/bottom. */
    public static float[] parseBounds(byte[] data) {
        try {
            for (Field f : protobuf(data)) {
                if (f.number == 7 && f.wire == 2) {
                    String json = text((byte[]) f.value);
                    Double left = Json.number(json, "left"), top = Json.number(json, "top");
                    Double right = Json.number(json, "right"), bottom = Json.number(json, "bottom");
                    if (right != null && bottom != null) {
                        double w = right - (left == null ? 0 : left), h = bottom - (top == null ? 0 : top);
                        if (w > 0 && h > 0 && Double.isFinite(w + h)) return new float[]{(float) w, (float) h};
                    }
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Fall through to the default page size.
        }
        return new float[]{DEFAULT_WIDTH, DEFAULT_HEIGHT};
    }

    /** Infinite-canvas tiles: tile id -> {left, top, right, bottom}. */
    public static Map<String, double[]> tileRects(byte[] data) {
        Map<String, double[]> out = new HashMap<>();
        for (Field f : protobuf(data)) {
            if (f.number != 1 || f.wire != 2) continue;
            String id = "";
            double[] rect = null;
            for (Field g : protobuf((byte[]) f.value)) {
                if (g.number == 1 && g.value instanceof byte[]) id = cString((byte[]) g.value, 0, ((byte[]) g.value).length);
                if (g.number == 6 && g.value instanceof byte[]) {
                    String json = text((byte[]) g.value);
                    rect = new double[]{orZero(Json.number(json, "left")), orZero(Json.number(json, "top")),
                            orZero(Json.number(json, "right")), orZero(Json.number(json, "bottom"))};
                }
            }
            if (!id.isEmpty() && rect != null) out.put(id, rect);
        }
        return out;
    }

    /** Line width for a pen; pens 5 and 21 respond to pressure. */
    public static float strokeWidth(int pen, float thickness, float pressure) {
        double p = Math.max(0, Math.min(pressure, 4095)) / 4095.0;
        if (pen == 5) return (float) Math.max(0.5, thickness * 1.37 * Math.pow(p, 0.59));
        if (pen == 21) return (float) (thickness * 2.35 * Math.pow(p, 0.43));
        return thickness;
    }

    public static boolean isPressurePen(int pen) { return pen == 5 || pen == 21; }

    // ---------------------------------------------------------------- helpers

    private static double orZero(Double d) { return d == null ? 0 : d; }

    private static String text(byte[] b) { return cString(b, 0, b.length); }

    private static String cString(byte[] b, int from, int len) {
        int end = from;
        while (end < from + len && b[end] != 0) end++;
        return new String(b, from, end - from, StandardCharsets.UTF_8).trim();
    }

    static byte[] readAll(java.io.InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /** Just enough JSON reading for the small objects BOOX embeds in protobuf fields. */
    static final class Json {
        private static final String NUM = "(-?\\d+(?:\\.\\d+)?(?:[eE][-+]?\\d+)?)";

        static Double number(String json, String key) {
            Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*" + NUM).matcher(json);
            return m.find() ? Double.valueOf(m.group(1)) : null;
        }

        static double[] numberArray(String json, String key) {
            Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[([^\\]]*)]").matcher(json);
            if (!m.find()) return null;
            String[] parts = m.group(1).split(",");
            double[] out = new double[parts.length];
            try {
                for (int i = 0; i < parts.length; i++) out[i] = Double.parseDouble(parts[i].trim());
            } catch (NumberFormatException e) {
                return null;
            }
            for (double d : out) if (!Double.isFinite(d)) return null;
            return out;
        }
    }

    /** Collects every value of a Collection into a list of Strings, skipping non-strings. */
    public static List<String> strings(Object value) {
        List<String> out = new ArrayList<>();
        if (value instanceof Collection) for (Object o : (Collection<?>) value) if (o instanceof String) out.add((String) o);
        return out;
    }
}
