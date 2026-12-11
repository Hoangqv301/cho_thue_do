package vn.chothue.sheet;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lớp truy cập dữ liệu: đọc cả file Sheet bằng một request rồi cache trong RAM; mọi thay đổi đi qua
 * {@link #write(Function)}: đọc lại dữ liệu mới nhất, thực hiện thay đổi, gom thành một batchUpdate.
 */
public class DataStore {

    private static final Logger log = LoggerFactory.getLogger(DataStore.class);

    private final SheetBackend backend;
    private final List<TabDef> defs;
    private final Duration ttl;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();

    private volatile Map<String, Table> snap;
    private volatile long loadedAt;

    public DataStore(SheetBackend backend, List<TabDef> defs, Duration ttl, Clock clock) {
        this.backend = backend;
        this.defs = defs;
        this.ttl = ttl;
        this.clock = clock;
    }

    public void init() {
        for (TabDef d : defs) {
            backend.ensureTab(d);
        }
        invalidate();
    }

    public String describe() {
        return backend.describe();
    }

    public void invalidate() {
        snap = null;
    }

    // ---------------------------------------------------------------- đọc

    public List<Row> all(TabDef t) {
        return snapshot().get(t.name()).rows.stream().filter(r -> !r.isEmpty()).map(Row::copy).toList();
    }

    public List<Row> where(TabDef t, Predicate<Row> p) {
        return all(t).stream().filter(p).toList();
    }

    public Optional<Row> find(TabDef t, String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return snapshot().get(t.name()).rows.stream().filter(r -> key.equals(r.getMa())).findFirst().map(Row::copy);
    }

    public Row get(TabDef t, String key) {
        return find(t, key).orElseThrow(() -> new NotFoundException("Không tìm thấy " + key + " trong " + t.name()));
    }

    private Map<String, Table> snapshot() {
        Map<String, Table> s = snap;
        if (s != null && clock.millis() - loadedAt < ttl.toMillis()) {
            return s;
        }
        lock.lock();
        try {
            if (snap == null || clock.millis() - loadedAt >= ttl.toMillis()) {
                snap = load();
                loadedAt = clock.millis();
            }
            return snap;
        } finally {
            lock.unlock();
        }
    }

    private Map<String, Table> load() {
        List<String> ranges = defs.stream().map(d -> SheetBackend.quote(d.name())).toList();
        List<List<List<Object>>> data = backend.batchGet(ranges);
        Map<String, Table> m = new HashMap<>();
        for (int i = 0; i < defs.size(); i++) {
            m.put(defs.get(i).name(), Table.of(defs.get(i), data.get(i)));
        }
        log.debug("Đã tải {} tab từ {}", defs.size(), backend.describe());
        return m;
    }

    // ---------------------------------------------------------------- ghi

    /** Chạy một thay đổi trên dữ liệu mới nhất; mọi dòng thêm/sửa được ghi trong một batchUpdate. */
    public <T> T write(Function<Tx, T> work) {
        lock.lock();
        try {
            Map<String, Table> fresh = load();
            snap = fresh;
            loadedAt = clock.millis();
            Tx tx = new Tx(fresh);
            T result;
            try {
                result = work.apply(tx);
            } catch (RuntimeException e) {
                snap = null; // dữ liệu trong RAM có thể đã bị sửa dở
                throw e;
            }
            List<SheetBackend.Mutation> mutations = tx.mutations();
            if (!mutations.isEmpty()) {
                try {
                    backend.apply(mutations);
                } finally {
                    snap = null; // đọc lại lần sau để có số dòng chính xác
                }
            }
            return result;
        } finally {
            lock.unlock();
        }
    }

    public void writeVoid(java.util.function.Consumer<Tx> work) {
        write(tx -> {
            work.accept(tx);
            return null;
        });
    }

    // ---------------------------------------------------------------- Table

    static final class Table {
        final TabDef def;
        final List<String> headers;
        final List<Row> rows;

        Table(TabDef def, List<String> headers, List<Row> rows) {
            this.def = def;
            this.headers = headers;
            this.rows = rows;
        }

        static Table of(TabDef def, List<List<Object>> values) {
            List<String> headers = new ArrayList<>();
            if (!values.isEmpty()) {
                for (Object o : values.get(0)) {
                    headers.add(o == null ? "" : o.toString().trim());
                }
            }
            if (headers.isEmpty()) {
                headers.addAll(def.columns());
            }
            List<Row> rows = new ArrayList<>();
            for (int i = 1; i < values.size(); i++) {
                List<Object> v = values.get(i);
                Row r = new Row(def, i + 1);
                for (int c = 0; c < headers.size(); c++) {
                    if (headers.get(c).isEmpty()) {
                        continue;
                    }
                    Object cell = c < v.size() ? v.get(c) : null;
                    r.putRaw(headers.get(c), cell == null ? "" : Row.toCell(cell));
                }
                rows.add(r);
            }
            return new Table(def, headers, rows);
        }

        List<Object> serialize(Row r) {
            List<Object> out = new ArrayList<>();
            for (String h : headers) {
                String v = h.isEmpty() ? "" : r.get(h);
                if (def.numeric().contains(h) && v.matches("-?\\d+")) {
                    out.add(Long.parseLong(v));
                } else {
                    out.add(v);
                }
            }
            return out;
        }
    }

    // ---------------------------------------------------------------- Tx

    /** Một lần thay đổi dữ liệu. Đọc qua Tx sẽ thấy cả các dòng vừa thêm. */
    public static final class Tx {

        private static final Pattern NUM = Pattern.compile("^[A-Z]+-(\\d+)$");

        private final Map<String, Table> tables;
        private final List<Row> inserted = new ArrayList<>();
        private final Map<String, Row> updated = new LinkedHashMap<>();

        Tx(Map<String, Table> tables) {
            this.tables = tables;
        }

        public List<Row> all(TabDef t) {
            List<Row> out = new ArrayList<>();
            tables.get(t.name()).rows.stream().filter(r -> !r.isEmpty()).forEach(out::add);
            inserted.stream().filter(r -> r.tab().name().equals(t.name())).forEach(out::add);
            return out;
        }

        public List<Row> where(TabDef t, Predicate<Row> p) {
            return all(t).stream().filter(p).toList();
        }

        public Optional<Row> find(TabDef t, String key) {
            return all(t).stream().filter(r -> key != null && key.equals(r.getMa())).findFirst();
        }

        public Row get(TabDef t, String key) {
            return find(t, key).orElseThrow(() -> new NotFoundException("Không tìm thấy " + key + " trong " + t.name()));
        }

        /** Thêm dòng; tự sinh mã nếu cột khóa trống. */
        public Row insert(Row r) {
            TabDef t = r.tab();
            if (r.getMa().isBlank()) {
                if (t.prefix() == null) {
                    throw new IllegalArgumentException("Tab " + t.name() + " cần khóa");
                }
                r.set(t.keyColumn(), nextKey(t));
            } else if (find(t, r.getMa()).isPresent()) {
                throw new IllegalStateException("Trùng mã " + r.getMa());
            }
            inserted.add(r);
            return r;
        }

        /** Đánh dấu dòng (lấy từ Tx này) đã sửa. */
        public void update(Row r) {
            if (r.rowNumber() == 0) {
                return; // dòng mới thêm: sẽ được ghi khi commit
            }
            updated.put(r.tab().name() + "#" + r.rowNumber(), r);
        }

        /** Xóa nội dung dòng (để trống), giữ nguyên thứ tự các dòng khác. */
        public void delete(Row r) {
            if (r.rowNumber() == 0) {
                inserted.remove(r);
                return;
            }
            Table tb = tables.get(r.tab().name());
            Row blank = new Row(r.tab(), r.rowNumber());
            for (String h : tb.headers) {
                if (!h.isEmpty()) {
                    blank.putRaw(h, "");
                }
            }
            tb.rows.replaceAll(x -> x.rowNumber() == r.rowNumber() ? blank : x);
            updated.put(r.tab().name() + "#" + r.rowNumber(), blank);
        }

        String nextKey(TabDef t) {
            long max = 0;
            for (Row r : all(t)) {
                Matcher m = NUM.matcher(r.getMa());
                if (m.matches() && r.getMa().startsWith(t.prefix() + "-")) {
                    max = Math.max(max, Long.parseLong(m.group(1)));
                }
            }
            return String.format("%s-%06d", t.prefix(), max + 1);
        }

        List<SheetBackend.Mutation> mutations() {
            List<SheetBackend.Mutation> out = new ArrayList<>();
            for (Row r : updated.values()) {
                out.add(new SheetBackend.Update(r.tab().name(), r.rowNumber(), tables.get(r.tab().name()).serialize(r)));
            }
            for (Row r : inserted) {
                out.add(new SheetBackend.Append(r.tab().name(), tables.get(r.tab().name()).serialize(r)));
            }
            return out;
        }
    }
}
