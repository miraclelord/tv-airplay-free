// SPDX-License-Identifier: GPL-3.0-only
package org.tvairplayfree.deviceprobe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Android-independent, deterministic report encoding, also exercised on the host JVM. */
public final class Report {
    public static final String PASS = "PASS";
    public static final String FAIL = "FAIL";
    public static final String NOT_RUN = "NOT_RUN";
    public static final String UNKNOWN = "UNKNOWN";
    private final Map<String, Object> root = map();
    private final List<Object> tests = new ArrayList<Object>();
    private final List<Object> errors = new ArrayList<Object>();

    public Report() {
        root.put("schemaVersion", 1);
        root.put("appVersion", "0.1.0");
        root.put("device", map());
        root.put("cpu", map());
        root.put("network", map());
        root.put("codecs", new ArrayList<Object>());
        root.put("decodeTests", tests);
        root.put("errors", errors);
        root.put("airPlayStatus", NOT_RUN);
        for (String asset : new String[] {"480p-baseline.mp4", "720p-main.mp4", "1080p-high.mp4"}) {
            Map<String, Object> pending = map();
            pending.put("asset", asset);
            pending.put("automaticStatus", NOT_RUN);
            pending.put("visualObservation", UNKNOWN);
            tests.add(pending);
        }
    }
    public static Map<String, Object> map() { return new LinkedHashMap<String, Object>(); }
    public synchronized void put(String key, Object value) { root.put(key, value); }
    public synchronized void error(String where, Throwable error) {
        Map<String, Object> entry = map();
        entry.put("where", where);
        entry.put("error", error.getClass().getName() + ": " + error.getMessage());
        errors.add(entry);
    }
    @SuppressWarnings("unchecked")
    public synchronized int addTest(Map<String, Object> result) {
        for (int i = 0; i < tests.size(); i++) {
            Map<String, Object> previous = (Map<String, Object>) tests.get(i);
            if (result.get("asset") != null && result.get("asset").equals(previous.get("asset"))
                    && NOT_RUN.equals(previous.get("automaticStatus"))) {
                tests.set(i, new LinkedHashMap<String, Object>(result));
                return i;
            }
        }
        tests.add(new LinkedHashMap<String, Object>(result));
        return tests.size() - 1;
    }
    @SuppressWarnings("unchecked")
    public synchronized void observe(int index, String observation) {
        if (index < 0 || index >= tests.size()) { throw new IllegalArgumentException("Unknown test"); }
        if (!PASS.equals(observation) && !FAIL.equals(observation) && !UNKNOWN.equals(observation)) {
            throw new IllegalArgumentException("Invalid observation");
        }
        ((Map<String, Object>) tests.get(index)).put("visualObservation", observation);
    }
    public synchronized String json() { return encode(root) + "\n"; }
    public synchronized String text() {
        return "电视设备检测 / TV AirPlay Free\n"
            + "PASS=通过; FAIL=失败; NOT_RUN=未执行; UNKNOWN=无法判断\n"
            + "codecs 仅为系统声明；decodeTests 为本地样片测试。\n"
            + "visualObservation 是用户单独确认的画面，不由输出帧数推断。\n"
            + "本报告不代表 AirPlay 连接或镜像已通过测试。\n\n" + pretty(root, 0) + "\n";
    }
    private static String pretty(Object value, int depth) {
        if (value instanceof Map) {
            StringBuilder b = new StringBuilder();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                for (int i = 0; i < depth; i++) { b.append("  "); }
                b.append(e.getKey()).append(": ");
                if (e.getValue() instanceof Map || e.getValue() instanceof List) { b.append('\n'); }
                b.append(pretty(e.getValue(), depth + 1)).append('\n');
            }
            return b.toString();
        }
        if (value instanceof List) {
            StringBuilder b = new StringBuilder();
            for (Object item : (List<?>) value) { b.append(pretty(item, depth)).append('\n'); }
            return b.toString();
        }
        return String.valueOf(value);
    }
    public static String encode(Object value) {
        if (value == null) { return "null"; }
        if (value instanceof String) { return quote((String) value); }
        if (value instanceof Boolean || value instanceof Number) {
            if ((value instanceof Double && (((Double) value).isNaN() || ((Double) value).isInfinite()))
                    || (value instanceof Float && (((Float) value).isNaN() || ((Float) value).isInfinite()))) {
                throw new IllegalArgumentException("Non-finite JSON number");
            }
            return value.toString();
        }
        StringBuilder b = new StringBuilder();
        if (value instanceof Map) {
            b.append('{');
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                if (b.length() > 1) { b.append(','); }
                b.append(quote(String.valueOf(e.getKey()))).append(':').append(encode(e.getValue()));
            }
            return b.append('}').toString();
        }
        if (value instanceof Iterable) {
            b.append('[');
            for (Object item : (Iterable<?>) value) {
                if (b.length() > 1) { b.append(','); }
                b.append(encode(item));
            }
            return b.append(']').toString();
        }
        throw new IllegalArgumentException("Unsupported JSON value: " + value.getClass());
    }
    private static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 32 || Character.isSurrogate(c)) {
                        String hex = Integer.toHexString(c);
                        b.append("\\u");
                        for (int p = hex.length(); p < 4; p++) { b.append('0'); }
                        b.append(hex);
                    } else { b.append(c); }
            }
        }
        return b.append('"').toString();
    }
}
