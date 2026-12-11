package vn.chothue.sheet;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.sheets.v4.Sheets;
import com.google.api.services.sheets.v4.SheetsScopes;
import com.google.api.services.sheets.v4.model.AddProtectedRangeRequest;
import com.google.api.services.sheets.v4.model.AddSheetRequest;
import com.google.api.services.sheets.v4.model.AppendCellsRequest;
import com.google.api.services.sheets.v4.model.AppendDimensionRequest;
import com.google.api.services.sheets.v4.model.BatchGetValuesResponse;
import com.google.api.services.sheets.v4.model.BatchUpdateSpreadsheetRequest;
import com.google.api.services.sheets.v4.model.BatchUpdateSpreadsheetResponse;
import com.google.api.services.sheets.v4.model.CellData;
import com.google.api.services.sheets.v4.model.ExtendedValue;
import com.google.api.services.sheets.v4.model.GridCoordinate;
import com.google.api.services.sheets.v4.model.GridProperties;
import com.google.api.services.sheets.v4.model.GridRange;
import com.google.api.services.sheets.v4.model.ProtectedRange;
import com.google.api.services.sheets.v4.model.Request;
import com.google.api.services.sheets.v4.model.RowData;
import com.google.api.services.sheets.v4.model.Sheet;
import com.google.api.services.sheets.v4.model.SheetProperties;
import com.google.api.services.sheets.v4.model.Spreadsheet;
import com.google.api.services.sheets.v4.model.UpdateCellsRequest;
import com.google.api.services.sheets.v4.model.ValueRange;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;

/** Truy cập Google Sheets bằng service account. Có retry khi gặp lỗi 429/5xx. */
public class GoogleSheetBackend implements SheetBackend {

    private static final Logger log = LoggerFactory.getLogger(GoogleSheetBackend.class);

    private final Sheets sheets;
    private final String spreadsheetId;
    private final Map<String, SheetProperties> props = new HashMap<>();

    public GoogleSheetBackend(String serviceAccountJson, String spreadsheetId) {
        this.spreadsheetId = spreadsheetId;
        try {
            String json = serviceAccountJson.trim();
            if (!json.startsWith("{")) {
                json = new String(Base64.getDecoder().decode(json), StandardCharsets.UTF_8);
            }
            GoogleCredentials cred = GoogleCredentials
                    .fromStream(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))
                    .createScoped(List.of(SheetsScopes.SPREADSHEETS));
            this.sheets = new Sheets.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance(),
                    new HttpCredentialsAdapter(cred)).setApplicationName("cho-thue-do").build();
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Không đọc được key service account (GOOGLE_SERVICE_ACCOUNT_JSON)", e);
        }
    }

    @Override
    public String describe() {
        return "Google Sheet " + spreadsheetId;
    }

    private synchronized void loadProps() {
        Spreadsheet s = call(() -> sheets.spreadsheets().get(spreadsheetId)
                .setFields("sheets.properties").execute());
        props.clear();
        for (Sheet sh : s.getSheets()) {
            props.put(sh.getProperties().getTitle(), sh.getProperties());
        }
    }

    private synchronized SheetProperties prop(String tab) {
        if (!props.containsKey(tab)) {
            loadProps();
        }
        SheetProperties p = props.get(tab);
        if (p == null) {
            throw new IllegalStateException("Sheet không có tab " + tab);
        }
        return p;
    }

    @Override
    public synchronized void ensureTab(TabDef def) {
        if (props.isEmpty()) {
            loadProps();
        }
        if (!props.containsKey(def.name())) {
            log.info("Tạo tab {}", def.name());
            BatchUpdateSpreadsheetResponse res = call(() -> sheets.spreadsheets().batchUpdate(spreadsheetId,
                    new BatchUpdateSpreadsheetRequest().setRequests(List.of(new Request().setAddSheet(
                            new AddSheetRequest().setProperties(new SheetProperties().setTitle(def.name())
                                    .setGridProperties(new GridProperties().setFrozenRowCount(1)
                                            .setColumnCount(Math.max(26, def.columns().size())))))))).execute());
            SheetProperties p = res.getReplies().get(0).getAddSheet().getProperties();
            props.put(def.name(), p);
            List<CellData> cells = new ArrayList<>();
            for (String c : def.columns()) {
                cells.add(cell(c));
            }
            // dòng tiêu đề + khóa dòng tiêu đề (chỉ cảnh báo khi sửa, vì chủ vẫn cần sửa dữ liệu)
            call(() -> sheets.spreadsheets().batchUpdate(spreadsheetId, new BatchUpdateSpreadsheetRequest()
                    .setRequests(List.of(
                            new Request().setUpdateCells(new UpdateCellsRequest()
                                    .setStart(new GridCoordinate().setSheetId(p.getSheetId()).setRowIndex(0).setColumnIndex(0))
                                    .setRows(List.of(new RowData().setValues(cells))).setFields("userEnteredValue")),
                            new Request().setAddProtectedRange(new AddProtectedRangeRequest().setProtectedRange(
                                    new ProtectedRange().setWarningOnly(true)
                                            .setDescription("Dòng tiêu đề – không đổi tên cột")
                                            .setRange(new GridRange().setSheetId(p.getSheetId()).setStartRowIndex(0).setEndRowIndex(1)))))))
                    .execute());
            return;
        }
        // tab đã có: thêm cột còn thiếu
        List<List<List<Object>>> got = batchGet(List.of(SheetBackend.quote(def.name()) + "!1:1"));
        List<String> header = new ArrayList<>();
        if (!got.get(0).isEmpty()) {
            got.get(0).get(0).forEach(o -> header.add(o == null ? "" : o.toString().trim()));
        }
        List<String> missing = def.columns().stream().filter(c -> !header.contains(c)).toList();
        if (missing.isEmpty()) {
            return;
        }
        log.info("Tab {}: thêm cột {}", def.name(), missing);
        SheetProperties p = prop(def.name());
        int needed = header.size() + missing.size();
        List<Request> reqs = new ArrayList<>();
        int current = p.getGridProperties().getColumnCount();
        if (current < needed) {
            reqs.add(new Request().setAppendDimension(new AppendDimensionRequest().setSheetId(p.getSheetId())
                    .setDimension("COLUMNS").setLength(needed - current)));
        }
        List<CellData> cells = new ArrayList<>();
        missing.forEach(c -> cells.add(cell(c)));
        reqs.add(new Request().setUpdateCells(new UpdateCellsRequest()
                .setStart(new GridCoordinate().setSheetId(p.getSheetId()).setRowIndex(0).setColumnIndex(header.size()))
                .setRows(List.of(new RowData().setValues(cells))).setFields("userEnteredValue")));
        call(() -> sheets.spreadsheets().batchUpdate(spreadsheetId, new BatchUpdateSpreadsheetRequest().setRequests(reqs)).execute());
        loadProps();
    }

    @Override
    public List<List<List<Object>>> batchGet(List<String> ranges) {
        BatchGetValuesResponse res = call(() -> sheets.spreadsheets().values().batchGet(spreadsheetId)
                .setRanges(ranges)
                .setValueRenderOption("UNFORMATTED_VALUE")
                .setDateTimeRenderOption("FORMATTED_STRING")
                .execute());
        List<List<List<Object>>> out = new ArrayList<>();
        for (ValueRange vr : res.getValueRanges()) {
            out.add(vr.getValues() == null ? new ArrayList<>() : vr.getValues());
        }
        return out;
    }

    @Override
    public void apply(List<Mutation> mutations) {
        if (mutations.isEmpty()) {
            return;
        }
        List<Request> reqs = new ArrayList<>();
        for (Mutation m : mutations) {
            int sheetId = prop(m.tab()).getSheetId();
            if (m instanceof Append a) {
                reqs.add(new Request().setAppendCells(new AppendCellsRequest().setSheetId(sheetId)
                        .setRows(List.of(rowData(a.values()))).setFields("userEnteredValue")));
            } else if (m instanceof Update u) {
                reqs.add(new Request().setUpdateCells(new UpdateCellsRequest()
                        .setStart(new GridCoordinate().setSheetId(sheetId).setRowIndex(u.rowNumber() - 1).setColumnIndex(0))
                        .setRows(List.of(rowData(u.values()))).setFields("userEnteredValue")));
            }
        }
        // một batchUpdate = áp dụng nguyên tử
        call(() -> sheets.spreadsheets().batchUpdate(spreadsheetId, new BatchUpdateSpreadsheetRequest().setRequests(reqs)).execute());
    }

    private static RowData rowData(List<Object> values) {
        List<CellData> cells = new ArrayList<>();
        for (Object v : values) {
            if (v == null || (v instanceof String s && s.isEmpty())) {
                cells.add(new CellData()); // xóa ô
            } else if (v instanceof Number n) {
                cells.add(new CellData().setUserEnteredValue(new ExtendedValue().setNumberValue(n.doubleValue())));
            } else {
                cells.add(cell(v.toString()));
            }
        }
        return new RowData().setValues(cells);
    }

    private static CellData cell(String s) {
        return new CellData().setUserEnteredValue(new ExtendedValue().setStringValue(s));
    }

    /** Gọi API, thử lại khi bị giới hạn (429) hoặc lỗi tạm thời (5xx). */
    private static <T> T call(Callable<T> c) {
        long wait = 1000;
        for (int attempt = 1;; attempt++) {
            try {
                return c.call();
            } catch (GoogleJsonResponseException e) {
                int code = e.getStatusCode();
                if ((code == 429 || code >= 500) && attempt < 5) {
                    log.warn("Sheets API lỗi {} – thử lại sau {} ms", code, wait);
                    sleep(wait);
                    wait *= 2;
                    continue;
                }
                throw new SheetException("Google Sheets báo lỗi " + code + ": " + e.getStatusMessage(), e);
            } catch (IOException e) {
                if (attempt < 3) {
                    sleep(wait);
                    wait *= 2;
                    continue;
                }
                throw new SheetException("Không kết nối được Google Sheets: " + e.getMessage(), e);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new SheetException(e.getMessage(), e);
            }
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new SheetException("Bị ngắt", ie);
        }
    }
}
