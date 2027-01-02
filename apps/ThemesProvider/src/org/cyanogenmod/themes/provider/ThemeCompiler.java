/*
 * Copyright (C) 2027 The CandyOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.cyanogenmod.themes.provider;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.util.Log;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CandyOS: compiles the parts of a CM11 theme that need compiled resources (styles, layouts,
 * XML drawables, colour lists, animations) into a resource overlay APK, with the phone's own
 * aapt2, as CM11 compiled them when a theme was applied.
 *
 * <p>CM11 themes were written for CM11's apps, so the theme is adapted on the way:
 * <ul>
 *   <li>references go where the resource really is: the theme itself, the target app
 *       ({@code @*target:type/name}) or the framework ({@code @*android:type/name});</li>
 *   <li>a style the target already has is merged into it, not replaced: the app keeps its
 *       own parent and attributes (Settings needs its preference theme, for one) and the
 *       theme's parent style and items are laid on top, so a light theme still makes the
 *       app light;</li>
 *   <li>anything aapt2 rejects (a resource this Android doesn't have, an attribute that no
 *       longer exists) is dropped and the rest compiled again, so one bad line never costs
 *       the whole theme.</li>
 * </ul>
 * Only run for the system (ThemeService) through {@link ThemesProvider#call}.
 */
final class ThemeCompiler {
    private static final String TAG = "ThemeCompiler";
    private static final String AAPT2 = "/system/bin/aapt2";
    private static final String FRAMEWORK = "/system/framework/framework-res.apk";
    private static final int MAX_PASSES = 12;

    /** Folders whose XML needs compiling (values is handled separately). */
    private static final Set<String> XML_TYPES = Set.of("layout", "drawable", "mipmap",
            "color", "anim", "animator", "interpolator", "menu", "xml", "transition");

    private static final Pattern REF = Pattern.compile(
            "(?<![\\w*])([@?])(\\+?)(\\*?)(?:([A-Za-z][\\w.]*):)?([a-z][a-z\\-]*)/([\\w.$]+)");

    private final Context mContext;
    private final String mTheme;
    private final String mTarget;
    private final File mWork;
    private Resources mTargetRes;
    private String mTargetApk;
    /** Merged styles to write, by values folder qualifier ("" or "v31"). */
    private final Map<String, StringBuilder> mStyles = new LinkedHashMap<>();
    /** The qualifier of the values folder being read. */
    private String mValuesCfg = "";
    /** Resources the theme itself defines for this target: "type/name". */
    private final Set<String> mLocal = new HashSet<>();

    ThemeCompiler(Context context, String themePkg, String target, File workRoot) {
        mContext = context;
        mTheme = themePkg;
        mTarget = target;
        mWork = new File(workRoot, sanitize(themePkg) + "/" + sanitize(target));
    }

    static File outputFor(File workRoot, String themePkg, String target) {
        return new File(workRoot, sanitize(themePkg) + "/" + sanitize(target) + "/overlay.apk");
    }

    private static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9_.]", "_");
    }

    /** Compiles the theme's parts for the target. Returns the overlay APK, or null. */
    File compile() {
        if (!new File(AAPT2).canExecute()) {
            Log.w(TAG, "no aapt2 on this build; theme styles can't be compiled");
            return null;
        }
        try {
            final PackageManager pm = mContext.getPackageManager();
            final ApplicationInfo ai = pm.getApplicationInfo(mTarget, 0);
            mTargetApk = ai.sourceDir;
            mTargetRes = "android".equals(mTarget) ? Resources.getSystem()
                    : pm.getResourcesForApplication(ai);
            final AssetManager assets = mContext.createPackageContext(mTheme, 0).getAssets();
            final String base = "overlays/" + mTarget + "/res";
            final String[] dirs = assets.list(base);
            if (dirs == null || dirs.length == 0) return null;

            deleteRecursive(mWork);
            final File res = new File(mWork, "res");
            res.mkdirs();

            // what the theme defines, and whether anything needs compiling at all
            boolean needed = false;
            final Map<String, List<String>> files = new LinkedHashMap<>();
            for (String dir : dirs) {
                final String[] names = assets.list(base + "/" + dir);
                if (names == null) continue;
                files.put(dir, List.of(names));
                final String type = dir.split("-")[0];
                for (String name : names) {
                    if (type.equals("values")) {
                        if (readValues(assets, base + "/" + dir + "/" + name)) needed = true;
                    } else {
                        mLocal.add(type + "/" + stripExt(name));
                        if (name.endsWith(".xml") && XML_TYPES.contains(type)) needed = true;
                    }
                }
            }
            if (!needed) return null;   // the theme's images and colours cover it all

            // copy, adapting XML on the way
            for (Map.Entry<String, List<String>> e : files.entrySet()) {
                final String dir = e.getKey();
                final String type = dir.split("-")[0];
                final File outDir = new File(res, dir);
                outDir.mkdirs();
                for (String name : e.getValue()) {
                    final String path = base + "/" + dir + "/" + name;
                    try {
                        if (type.equals("values")) {
                            mValuesCfg = dir.indexOf('-') < 0 ? "" : dir.substring(dir.indexOf('-') + 1);
                            final String xml = adaptValues(assets, path);
                            if (xml != null) write(new File(outDir, name), xml);
                        } else if (name.endsWith(".xml")) {
                            write(new File(outDir, name), adaptXml(read(assets, path)));
                        } else {
                            try (InputStream in = assets.open(path);
                                    OutputStream os = new FileOutputStream(new File(outDir,
                                            name))) {
                                in.transferTo(os);
                            }
                        }
                    } catch (Exception ex) {
                        Log.i(TAG, "leaving out " + path + ": " + ex);
                    }
                }
            }
            // the styles, each in the folder the target's own version lives in
            for (Map.Entry<String, StringBuilder> e : mStyles.entrySet()) {
                final File d = new File(res, e.getKey().isEmpty() ? "values"
                        : "values-" + e.getKey());
                d.mkdirs();
                write(new File(d, "candy_styles.xml"), "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                        + "<resources>\n" + e.getValue() + "</resources>\n");
            }
            return build(res);
        } catch (Exception e) {
            Log.w(TAG, mTheme + " -> " + mTarget + ": not compiled", e);
            return null;
        }
    }

    // ---- reading -----------------------------------------------------------------------

    private static String read(AssetManager assets, String path) throws IOException {
        try (InputStream in = assets.open(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void write(File f, String s) throws IOException {
        Files.writeString(f.toPath(), s);
    }

    private static String stripExt(String name) {
        final int dot = name.indexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }

    /** Notes the values a theme defines; true if any of them needs compiling. */
    private boolean readValues(AssetManager assets, String path) {
        boolean needed = false;
        try (InputStream in = assets.open(path)) {
            final XmlPullParser p = XmlPullParserFactory.newInstance().newPullParser();
            p.setInput(in, null);
            int ev;
            while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
                if (ev != XmlPullParser.START_TAG || p.getDepth() != 2) continue;
                String tag = p.getName();
                final String name = p.getAttributeValue(null, "name");
                if (name == null) continue;
                if ("item".equals(tag)) tag = p.getAttributeValue(null, "type");
                if (tag == null) continue;
                final String type = tag.endsWith("-array") ? "array" : tag;
                mLocal.add(type + "/" + name);
                if (type.equals("style") || type.equals("array") || type.equals("plurals")) {
                    needed = true;
                }
            }
        } catch (Exception e) {
            Log.i(TAG, "can't read " + path + ": " + e);
        }
        return needed;
    }

    // ---- adapting ----------------------------------------------------------------------

    private boolean targetHas(String type, String name) {
        return mTargetRes.getIdentifier(name, type, mTarget) != 0;
    }

    private static boolean frameworkHas(String type, String name) {
        return Resources.getSystem().getIdentifier(name, type, "android") != 0;
    }

    /** One reference, pointed at where the resource really is. */
    private String ref(String sigil, String plus, String pkg, String type, String name) {
        if (!plus.isEmpty()) {
            // a theme layout's views must keep the app's own IDs, or its code can't find them
            if (!"android".equals(mTarget) && targetHas(type, name)) {
                return sigil + "*" + mTarget + ":" + type + "/" + name;
            }
            if (frameworkHas(type, name)) return sigil + "*android:" + type + "/" + name;
            return sigil + plus + type + "/" + name;
        }
        if ("android".equals(pkg)) return sigil + "*android:" + type + "/" + name;
        if (pkg != null && !pkg.equals(mTarget)) return null;   // some other app: can't
        if (pkg == null && mLocal.contains(type + "/" + name)) return sigil + type + "/" + name;
        if (!"android".equals(mTarget) && targetHas(type, name)) {
            return sigil + "*" + mTarget + ":" + type + "/" + name;
        }
        if (frameworkHas(type, name)) return sigil + "*android:" + type + "/" + name;
        return null;
    }

    /** Rewrites every reference in a piece of XML; unknown ones are left for aapt2 to flag. */
    private String adaptXml(String xml) {
        final Matcher m = REF.matcher(xml);
        final StringBuilder sb = new StringBuilder();
        while (m.find()) {
            final String r = ref(m.group(1), m.group(2), m.group(4), m.group(5), m.group(6));
            m.appendReplacement(sb, Matcher.quoteReplacement(r != null ? r : m.group(0)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** A values file, one element per line, styles merged with the target's. */
    private String adaptValues(AssetManager assets, String path) throws Exception {
        final StringBuilder out = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<resources xmlns:tools=\"http://schemas.android.com/tools\">\n");
        int kept = 0;
        try (InputStream in = assets.open(path)) {
            final XmlPullParser p = XmlPullParserFactory.newInstance().newPullParser();
            p.setInput(in, null);
            int ev;
            while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
                if (ev != XmlPullParser.START_TAG || p.getDepth() != 2) continue;
                String tag = p.getName();
                // attribute declarations, comments for the doc tool and the like can't go in
                // an overlay
                if (tag.equals("attr") || tag.equals("declare-styleable") || tag.equals("skip")
                        || tag.equals("eat-comment") || tag.equals("public")
                        || tag.equals("add-resource") || tag.equals("java-symbol")) {
                    skip(p);
                    continue;
                }
                if (tag.equals("style")) {
                    style(p);
                    continue;
                }
                final String line = element(p);
                if (line != null) {
                    out.append(line);
                    kept++;
                }
            }
        }
        out.append("</resources>\n");
        return kept > 0 ? out.toString() : null;
    }

    private static void skip(XmlPullParser p) throws Exception {
        int depth = 1;
        while (depth > 0) {
            final int ev = p.next();
            if (ev == XmlPullParser.START_TAG) depth++;
            else if (ev == XmlPullParser.END_TAG) depth--;
        }
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /** Any non-style resource (colour, string-array, plurals...), rewritten, on its lines. */
    private String element(XmlPullParser p) throws Exception {
        final String tag = p.getName();
        final StringBuilder sb = new StringBuilder("  <").append(tag);
        for (int i = 0; i < p.getAttributeCount(); i++) {
            sb.append(' ').append(p.getAttributeName(i)).append("=\"")
                    .append(esc(p.getAttributeValue(i))).append('"');
        }
        sb.append('>');
        final StringBuilder inner = new StringBuilder();
        int depth = 1;
        while (depth > 0) {
            final int ev = p.next();
            if (ev == XmlPullParser.START_TAG) {
                depth++;
                inner.append("\n    <").append(p.getName());
                for (int i = 0; i < p.getAttributeCount(); i++) {
                    inner.append(' ').append(p.getAttributeName(i)).append("=\"")
                            .append(esc(p.getAttributeValue(i))).append('"');
                }
                inner.append('>');
            } else if (ev == XmlPullParser.END_TAG) {
                depth--;
                if (depth > 0) inner.append("</").append(p.getName()).append('>');
            } else if (ev == XmlPullParser.TEXT) {
                inner.append(esc(p.getText()));
            }
        }
        final String body = adaptXml(inner.toString());
        sb.append(body).append(body.contains("\n") ? "\n  " : "").append("</").append(tag)
                .append(">\n");
        return sb.toString();
    }

    /** A style: the theme's, merged into the target's own if it has one. */
    private void style(XmlPullParser p) throws Exception {
        final String name = p.getAttributeValue(null, "name");
        String parent = p.getAttributeValue(null, "parent");
        final LinkedHashMap<String, String> items = new LinkedHashMap<>();
        int depth = 1;
        String itemName = null;
        StringBuilder text = null;
        while (depth > 0) {
            final int ev = p.next();
            if (ev == XmlPullParser.START_TAG) {
                depth++;
                if ("item".equals(p.getName())) {
                    itemName = p.getAttributeValue(null, "name");
                    text = new StringBuilder();
                }
            } else if (ev == XmlPullParser.TEXT && text != null) {
                text.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG) {
                depth--;
                if ("item".equals(p.getName()) && itemName != null && text != null) {
                    final String attr = attrName(itemName);
                    if (attr != null) items.put(attr, adaptXml(text.toString().trim()));
                    itemName = null;
                    text = null;
                }
            }
        }
        if (name == null) return;

        String parentRef = parent != null ? styleRef(parent) : null;
        final LinkedHashMap<String, String> merged = new LinkedHashMap<>();
        String cfg = mValuesCfg;
        final StyleDump own = "android".equals(mTarget)
                ? StyleDump.framework().get(name)
                : StyleDump.of(mTargetApk, mTarget, mTargetRes).get(name);
        if (own != null && own.unsure) {
            // the app's own version couldn't be read fully: replacing it could break the app
            Log.i(TAG, "leaving out style " + name + " (can't read " + mTarget + "'s own)");
            return;
        }
        if (own != null) {
            // keep the target's parent and its own items, then lay the theme's parent style
            // (flattened) and the theme's items over them
            merged.putAll(own.items);
            if (parentRef != null && !parentRef.equals(own.parentRef)) {
                merged.putAll(flatten(parentRef, 0));
            }
            parentRef = own.parentRef;
            cfg = own.cfg;
        }
        merged.putAll(items);

        final StringBuilder sb = new StringBuilder("  <style name=\"").append(esc(name))
                .append('"');
        if (parentRef != null) sb.append(" parent=\"").append(esc(parentRef)).append('"');
        else if (name.indexOf('.') >= 0) sb.append(" parent=\"\"");
        sb.append(">\n");
        for (Map.Entry<String, String> e : merged.entrySet()) {
            sb.append("    <item name=\"").append(esc(e.getKey())).append("\">")
                    .append(esc(e.getValue())).append("</item>\n");
        }
        sb.append("  </style>\n");
        mStyles.computeIfAbsent(cfg, k -> new StringBuilder()).append(sb);
    }

    /** An item's attribute name, qualified for the overlay. */
    private String attrName(String n) {
        if (n.startsWith("android:")) return n;
        if (n.startsWith("*android:")) return n.substring(1);
        final String bare = n.startsWith("*") ? n.substring(1) : n;
        if (bare.indexOf(':') >= 0) {
            final String pkg = bare.substring(0, bare.indexOf(':'));
            return pkg.equals(mTarget) ? "*" + bare : null;
        }
        if (!"android".equals(mTarget) && targetHas("attr", bare)) return "*" + mTarget + ":" + bare;
        if (frameworkHas("attr", bare)) return "android:" + bare;
        return null;
    }

    /** A parent="" value as a reference: "Theme.Foo", "@style/Foo", "@android:style/Foo". */
    private String styleRef(String parent) {
        String p = parent.trim();
        if (p.isEmpty()) return null;
        if (!p.startsWith("@")) p = "@style/" + p;
        final Matcher m = REF.matcher(p);
        if (!m.matches()) return null;
        return ref("@", "", m.group(4), "style", m.group(6));
    }

    /** All items a style and its ancestors set (child wins), from aapt2's dumps. */
    private Map<String, String> flatten(String styleRef, int depth) {
        final LinkedHashMap<String, String> out = new LinkedHashMap<>();
        if (styleRef == null || depth > 16) return out;
        final boolean fw = styleRef.startsWith("@*android:") || styleRef.startsWith("@android:");
        final String name = styleRef.substring(styleRef.indexOf('/') + 1);
        final StyleDump sd = fw ? StyleDump.framework().get(name)
                : StyleDump.of(mTargetApk, mTarget, mTargetRes).get(name);
        if (sd == null) return out;
        out.putAll(flatten(sd.parentRef, depth + 1));
        out.putAll(sd.items);
        return out;
    }

    // ---- building ----------------------------------------------------------------------

    private File build(File res) throws Exception {
        final File manifest = new File(mWork, "AndroidManifest.xml");
        write(manifest, "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                + "    package=\"candytheme." + sanitize(mTarget) + "\">\n"
                + "  <overlay android:targetPackage=\"" + mTarget + "\" android:isStatic=\"false\""
                + " android:priority=\"1000\" />\n"
                + "  <application android:hasCode=\"false\" />\n</manifest>\n");
        final File flats = new File(mWork, "flat");
        final File apk = new File(mWork, "overlay.apk");
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            deleteRecursive(flats);
            flats.mkdirs();
            // compile file by file, so a file aapt2 can't read is simply left out
            final List<File> sources = new ArrayList<>();
            collect(res, sources);
            boolean any = false;
            for (File f : sources) {
                final Result r = run(AAPT2, "compile", "-o", flats.getPath(), f.getPath());
                if (r.code != 0) {
                    if (!dropForErrors(r.output, f)) f.delete();
                    Log.i(TAG, "compile: left out or trimmed " + f.getName());
                } else {
                    any = true;
                }
            }
            if (!any) return null;
            final List<String> cmd = new ArrayList<>(List.of(AAPT2, "link",
                    "-I", FRAMEWORK, "--manifest", manifest.getPath(),
                    "--package-id", "0x7e", "--allow-reserved-package-id",
                    "--min-sdk-version", "29", "--target-sdk-version", "29",
                    "--no-resource-removal", "-o", apk.getPath()));
            if (!"android".equals(mTarget)) cmd.addAll(List.of("-I", mTargetApk));
            final File[] fl = flats.listFiles();
            if (fl == null || fl.length == 0) return null;
            for (File f : fl) cmd.add(f.getPath());
            final Result r = run(cmd.toArray(new String[0]));
            if (r.code == 0 && apk.isFile()) {
                Log.i(TAG, mTheme + " -> " + mTarget + ": compiled (pass " + (pass + 1) + ")");
                return apk;
            }
            if (!dropForErrors(r.output, null)) {
                Log.w(TAG, mTheme + " -> " + mTarget + ": aapt2 link failed:\n" + r.output);
                return null;
            }
        }
        return null;
    }

    private static void collect(File dir, List<File> out) {
        final File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (k.isDirectory()) collect(k, out);
            else out.add(k);
        }
    }

    private static final Pattern ERR = Pattern.compile("^(/[^:]+):(\\d+)(?::\\d+)?: error");

    /**
     * Removes what aapt2 complained about: the line (an item, or a whole one-line resource)
     * in a values file, or the file itself. True if anything was removed.
     */
    private static boolean dropForErrors(String output, File onlyFile) {
        boolean dropped = false;
        final Map<String, Set<Integer>> lines = new HashMap<>();
        for (String line : output.split("\n")) {
            final Matcher m = ERR.matcher(line);
            if (!m.find()) continue;
            lines.computeIfAbsent(m.group(1), k -> new HashSet<>())
                    .add(Integer.parseInt(m.group(2)));
        }
        for (Map.Entry<String, Set<Integer>> e : lines.entrySet()) {
            final File f = new File(e.getKey());
            if (!f.isFile() || (onlyFile != null && !f.equals(onlyFile))) continue;
            if (!f.getParentFile().getName().startsWith("values")) {
                dropped |= f.delete();
                continue;
            }
            try {
                final List<String> src = Files.readAllLines(f.toPath());
                final List<String> kept = new ArrayList<>();
                int skipUntilClose = -1;
                for (int i = 0; i < src.size(); i++) {
                    final String l = src.get(i);
                    final boolean bad = e.getValue().contains(i + 1);
                    if (skipUntilClose >= 0) {
                        if (l.trim().startsWith("</") && indent(l) <= skipUntilClose) {
                            skipUntilClose = -1;
                        }
                        continue;
                    }
                    if (bad) {
                        dropped = true;
                        // an opening line of a multi-line resource: drop it all
                        if (indent(l) == 2 && !l.trim().endsWith("/>")
                                && !l.contains("</")) {
                            skipUntilClose = 2;
                        }
                        continue;
                    }
                    kept.add(l);
                }
                Files.write(f.toPath(), kept);
            } catch (IOException ex) {
                dropped |= f.delete();
            }
        }
        return dropped;
    }

    private static int indent(String l) {
        int i = 0;
        while (i < l.length() && l.charAt(i) == ' ') i++;
        return i;
    }

    static final class Result {
        final int code;
        final String output;

        Result(int code, String output) {
            this.code = code;
            this.output = output;
        }
    }

    /** Runs a command, handing every output line to {@code lines}; the exit code, or -1. */
    static int stream(java.util.function.Consumer<String> lines, String... cmd) {
        try {
            final Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) lines.accept(line);
            }
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return -1;
            }
            return p.exitValue();
        } catch (Exception e) {
            return -1;
        }
    }

    static Result run(String... cmd) {
        try {
            final Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            final StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (sb.length() < 200_000) sb.append(line).append('\n');
                }
            }
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return new Result(-1, sb.toString());
            }
            return new Result(p.exitValue(), sb.toString());
        } catch (Exception e) {
            return new Result(-1, String.valueOf(e));
        }
    }

    static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            final File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }

    // ---- styles of installed APKs, from "aapt2 dump resources" -------------------------

    /** One style as aapt2 prints it. */
    static final class StyleDump {
        String parentRef;
        /** The configuration these items are from: "" (default) or "vNN", the newest. */
        String cfg = "";
        private int mApi = -1;
        /** Something in this style couldn't be read (an ID with no name, say). */
        boolean unsure;
        final LinkedHashMap<String, String> items = new LinkedHashMap<>();

        private static final Map<String, Map<String, StyleDump>> CACHE = new HashMap<>();

        static Map<String, StyleDump> framework() {
            return of(FRAMEWORK, "android", Resources.getSystem());
        }

        /** Every style in an APK (newest plain configuration), by name; cached per file. */
        static synchronized Map<String, StyleDump> of(String apk, String pkg, Resources res) {
            final String key = apk + "@" + new File(apk).lastModified();
            Map<String, StyleDump> m = CACHE.get(key);
            if (m != null) return m;
            final DumpParser parser = new DumpParser(pkg, res);
            stream(parser::line, AAPT2, "dump", "resources", apk);
            CACHE.put(key, parser.styles);
            return parser.styles;
        }

        /** Reads "aapt2 dump resources" output one line at a time, keeping the styles. */
        private static final class DumpParser {
            private static final Pattern RESOURCE =
                    Pattern.compile("^\\s+resource 0x[0-9a-f]+ style/(\\S+)");
            private static final Pattern CONFIG = Pattern.compile(
                    "^\\s+\\(([^)]*)\\) \\(style\\)(?:.*parent=(\\S+))?");
            private static final Pattern ITEM =
                    Pattern.compile("^\\s+(\\w+)\\(0x([0-9a-f]{8})\\)=(.*)$");
            // an attribute aapt2 couldn't name (a framework one, dumped without the framework)
            private static final Pattern RAW_ITEM =
                    Pattern.compile("^\\s+0x([0-9a-f]{8})=(.*)$");

            final Map<String, StyleDump> styles = new HashMap<>();
            private final String mPkg;
            private final Resources mRes;
            private StyleDump mCur;
            private boolean mInConfig;

            DumpParser(String pkg, Resources res) {
                mPkg = pkg;
                mRes = res;
            }

            void line(String line) {
                try {
                    parse(line);
                } catch (RuntimeException e) {
                    // a line we don't understand: ignore it
                }
            }

            private void parse(String line) {
                Matcher mm = RESOURCE.matcher(line);
                if (mm.find()) {
                    mCur = new StyleDump();
                    styles.put(mm.group(1), mCur);
                    mInConfig = false;
                    return;
                }
                if (line.trim().startsWith("resource ") || line.trim().startsWith("type ")) {
                    mCur = null;
                    return;
                }
                if (mCur == null) return;
                mm = CONFIG.matcher(line);
                if (mm.find()) {
                    // the default configuration, or a plain API level: keep the newest
                    final String q = mm.group(1);
                    final int api = q.isEmpty() ? 0
                            : q.matches("v\\d+") ? Integer.parseInt(q.substring(1)) : -1;
                    mInConfig = api >= 0 && api > mCur.mApi;
                    if (mInConfig) {
                        mCur.mApi = api;
                        mCur.cfg = q;
                        mCur.items.clear();
                        mCur.unsure = false;
                        mCur.parentRef = null;
                        if (mm.group(2) != null) {
                            mCur.parentRef = dumpRef(mm.group(2), mPkg, mRes);
                            if (mCur.parentRef == null) mCur.unsure = true;
                        }
                    }
                    return;
                }
                if (!mInConfig) return;
                String attr;
                String raw;
                mm = ITEM.matcher(line);
                if (mm.find()) {
                    attr = attrFor((int) Long.parseLong(mm.group(2), 16), mm.group(1), mPkg);
                    raw = mm.group(3).trim();
                } else {
                    mm = RAW_ITEM.matcher(line);
                    if (!mm.find()) return;
                    final int id = (int) Long.parseLong(mm.group(1), 16);
                    attr = attrFor(id, nameOf(mRes, id), mPkg);
                    raw = mm.group(2).trim();
                }
                if (attr == null) {
                    mCur.unsure = true;
                    return;
                }
                final String value = dumpValue(raw, mPkg, mRes);
                if (value != null) mCur.items.put(attr, value);
                else mCur.unsure = true;
            }
        }

        /** An attribute's name for an item: "android:foo" or "*pkg:foo". */
        private static String attrFor(int id, String name, String pkg) {
            if (name == null) return null;
            if (name.indexOf('/') >= 0) name = name.substring(name.indexOf('/') + 1);
            if (name.indexOf(':') >= 0) name = name.substring(name.indexOf(':') + 1);
            return (id >>> 24) == 0x01 ? "android:" + name : "*" + pkg + ":" + name;
        }

        /** "package:type/name" for an ID, asking the framework or the target. */
        private static String nameOf(Resources res, int id) {
            try {
                return (id >>> 24) == 0x01 ? Resources.getSystem().getResourceName(id)
                        : res.getResourceName(id);
            } catch (Resources.NotFoundException e) {
                return null;
            }
        }

        /** "style/Theme.Holo", "android:style/Theme.Holo" or "0x0103006e" as a reference. */
        private static String dumpRef(String s, String pkg, Resources res) {
            if (s.startsWith("@")) s = s.substring(1);
            if (s.startsWith("0x")) {
                final String n;
                try {
                    n = nameOf(res, (int) Long.parseLong(s.substring(2), 16));
                } catch (NumberFormatException e) {
                    return null;
                }
                return n == null ? null : "@*" + n;
            }
            if (s.indexOf(':') >= 0) {
                final String p = s.substring(0, s.indexOf(':'));
                return "@*" + p + ":" + s.substring(s.indexOf(':') + 1);
            }
            return "@*" + pkg + ":" + s;
        }

        /** An item value as aapt2 prints it, in XML form, or null if it can't be written. */
        private static String dumpValue(String v, String pkg, Resources res) {
            if (v.startsWith("(")) return null;
            if (v.startsWith("@null")) return "@null";
            if (v.startsWith("@") || v.startsWith("?")) {
                String body = v.substring(1);
                final int sp = body.indexOf(' ');
                if (sp > 0) body = body.substring(0, sp);
                final String r = dumpRef(body, pkg, res);
                return r == null ? null : v.charAt(0) + r.substring(1);
            }
            if (v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2) {
                return v.substring(1, v.length() - 1);
            }
            if (v.startsWith("#") || v.matches("-?[0-9.]+(dp|dip|sp|px|pt|mm|in|%|%p)?")
                    || v.equals("true") || v.equals("false")) {
                return v;
            }
            if (v.matches("0x[0-9a-fA-F]+")) return String.valueOf(Long.decode(v).intValue());
            return null;
        }
    }
}
