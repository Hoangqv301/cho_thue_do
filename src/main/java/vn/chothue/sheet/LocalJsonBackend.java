package vn.chothue.sheet;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

/**
 * Lưu dữ liệu trong một file JSON cục bộ, mô phỏng Google Sheet. Dùng khi chạy thử trên máy hoặc trong test
 * (path = null: chỉ giữ trong bộ nhớ).
 */
public class LocalJsonBackend implements SheetBackend {

    private static final Pattern RANGE = Pattern.compile("^'((?:[^']|'')+)'(?:!(.+))?$");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private final Map<String, List<List<String>>> tabs = new LinkedHashMap<>();

    public LocalJsonBackend(Path path) {
        this.path = path;
        if (path != null && Files.exists(path)) {
            try {
                Map<String, List<List<String>>> loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8),
                        new TypeToken<Map<String, List<List<String>>>>() {
                        }.getType());
                if (loaded != null) {
                    loaded.forEach((k, v) -> tabs.put(k, new ArrayList<>(v.stream().map(r -> (List<String>) new ArrayList<>(r)).toList())));
                }
            } catch (IOException e) {
                throw new IllegalStateException("Không đọc được " + path, e);
            }
        }
    }

    @Override
    public String describe() {
        return path == null ? "Bộ nhớ (test)" : "File cục bộ " + path.toAbsolutePath();
    }

    @Override
    public synchronized void ensureTab(TabDef def) {
        List<List<String>> rows = tabs.computeIfAbsent(def.name(), k -> new ArrayList<>());
        if (rows.isEmpty()) {
            rows.add(new ArrayList<>(def.columns()));
        } else {
            List<String> header = rows.get(0);
            for (String c : def.columns()) {
                if (!header.contains(c)) {
                    header.add(c);
                }
            }
        }
        save();
    }

    @Override
    public synchronized List<List<List<Object>>> batchGet(List<String> ranges) {
        List<List<List<Object>>> out = new ArrayList<>();
        for (String r : ranges) {
            out.add(read(r));
        }
        return out;
    }

    private List<List<Object>> read(String range) {
        Matcher m = RANGE.matcher(range);
        if (!m.matches()) {
            throw new IllegalArgumentException("Vùng không hợp lệ: " + range);
        }
        String tab = m.group(1).replace("''", "'");
        List<List<String>> rows = tabs.getOrDefault(tab, List.of());
        String part = m.group(2);
        List<List<Object>> out = new ArrayList<>();
        if (part == null) {
            rows.forEach(r -> out.add(new ArrayList<>(r)));
        } else if (part.matches("\\d+:\\d+")) {
            int from = Integer.parseInt(part.split(":")[0]);
            int to = Integer.parseInt(part.split(":")[1]);
            for (int i = from; i <= to && i <= rows.size(); i++) {
                out.add(new ArrayList<>(rows.get(i - 1)));
            }
        } else if (part.matches("[A-Z]+:[A-Z]+")) {
            int col = SheetBackend.columnIndex(part.split(":")[0]);
            for (List<String> r : rows) {
                out.add(col < r.size() && !r.get(col).isEmpty() ? new ArrayList<>(List.of(r.get(col))) : new ArrayList<>());
            }
        } else {
            throw new IllegalArgumentException("Vùng không hỗ trợ: " + range);
        }
        // giống Google: bỏ các dòng trống ở cuối
        while (!out.isEmpty() && out.get(out.size() - 1).stream().allMatch(v -> v == null || v.toString().isEmpty())) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    @Override
    public synchronized void apply(List<Mutation> mutations) {
        for (Mutation mu : mutations) {
            List<List<String>> rows = tabs.get(mu.tab());
            if (rows == null) {
                throw new IllegalStateException("Chưa có tab " + mu.tab());
            }
            if (mu instanceof Append a) {
                // giống Google appendCells: thêm sau dòng cuối có dữ liệu
                while (!rows.isEmpty() && rows.get(rows.size() - 1).stream().allMatch(String::isEmpty)) {
                    rows.remove(rows.size() - 1);
                }
                rows.add(toStrings(a.values()));
            } else if (mu instanceof Update u) {
                while (rows.size() < u.rowNumber()) {
                    rows.add(new ArrayList<>());
                }
                rows.set(u.rowNumber() - 1, toStrings(u.values()));
            }
        }
        save();
    }

    private static List<String> toStrings(List<Object> values) {
        List<String> r = new ArrayList<>();
        for (Object v : values) {
            r.add(v == null ? "" : v.toString());
        }
        return r;
    }

    private void save() {
        if (path == null) {
            return;
        }
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(tabs), StandardCharsets.UTF_8);
            Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Không ghi được " + path, e);
        }
    }
}
