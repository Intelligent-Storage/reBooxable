package io.github.intelligent_storage.rebooxable.format;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Finds the cover image and title inside an EPUB file. */
public final class EpubCover {
    private EpubCover() {}

    public static final class Info {
        public String title;
        public byte[] cover;
    }

    public static Info read(File epub) {
        Info info = new Info();
        try (ZipFile zip = new ZipFile(epub)) {
            String container = entryText(zip, "META-INF/container.xml");
            if (container == null) return info;
            String opfPath = attr(firstTag(container, "rootfile"), "full-path");
            if (opfPath == null) return info;
            String opf = entryText(zip, opfPath);
            if (opf == null) return info;
            String base = opfPath.contains("/") ? opfPath.substring(0, opfPath.lastIndexOf('/') + 1) : "";

            Matcher t = Pattern.compile("<(?:dc:)?title[^>]*>([^<]+)</(?:dc:)?title>", Pattern.CASE_INSENSITIVE).matcher(opf);
            if (t.find()) info.title = unescape(t.group(1).trim());

            String href = null;
            // EPUB 3: <item properties="cover-image" href="...">
            Matcher items = Pattern.compile("<item\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
            String coverId = null;
            Matcher meta = Pattern.compile("<meta\\b[^>]*name=\"cover\"[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
            if (meta.find()) coverId = attr(meta.group(), "content");
            String fallback = null;
            while (items.find()) {
                String item = items.group();
                String props = attr(item, "properties");
                String id = attr(item, "id");
                String h = attr(item, "href");
                String type = attr(item, "media-type");
                if (h == null) continue;
                if (props != null && props.contains("cover-image")) { href = h; break; }
                if (coverId != null && coverId.equals(id)) href = h;
                if (fallback == null && type != null && type.startsWith("image/")
                        && ((id != null && id.toLowerCase().contains("cover")) || h.toLowerCase().contains("cover"))) fallback = h;
            }
            if (href == null) href = fallback;
            if (href == null) return info;
            String path = normalize(base + unescape(href));
            ZipEntry entry = zip.getEntry(path);
            if (entry == null) return info;
            try (InputStream in = zip.getInputStream(entry)) { info.cover = BooxNotePages.readAll(in); }
        } catch (IOException | RuntimeException ignored) {
            // A damaged EPUB just gets a plain cover.
        }
        return info;
    }

    private static String entryText(ZipFile zip, String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) { return new String(BooxNotePages.readAll(in), StandardCharsets.UTF_8); }
    }

    private static String firstTag(String xml, String tag) {
        Matcher m = Pattern.compile("<" + tag + "\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(xml);
        return m.find() ? m.group() : "";
    }

    static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*([\"'])(.*?)\\1", Pattern.CASE_INSENSITIVE).matcher(tag);
        return m.find() ? m.group(2) : null;
    }

    private static String unescape(String s) {
        String out = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'");
        try { return java.net.URLDecoder.decode(out.replace("+", "%2B"), "UTF-8"); } catch (Exception e) { return out; }
    }

    static String normalize(String path) {
        java.util.Deque<String> parts = new java.util.ArrayDeque<>();
        for (String p : path.split("/")) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.equals("..")) { if (!parts.isEmpty()) parts.removeLast(); } else parts.addLast(p);
        }
        return String.join("/", parts);
    }
}
