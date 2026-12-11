package vn.chothue.sheet;

import java.util.List;

/** Nơi lưu trữ dạng bảng tính: Google Sheets (thật) hoặc file JSON cục bộ (dev/test). */
public interface SheetBackend {

    /** Mô tả ngắn để hiển thị (ví dụ "Google Sheet 1AbC..."). */
    String describe();

    /** Tạo tab nếu chưa có, thêm các cột còn thiếu vào dòng tiêu đề. */
    void ensureTab(TabDef def);

    /**
     * Đọc nhiều vùng trong một request. Vùng dạng A1: {@code 'Tab'}, {@code 'Tab'!1:1}, {@code 'Tab'!5:5},
     * {@code 'Tab'!C:C}. Kết quả theo dòng; các ô cuối trống có thể bị lược bớt.
     */
    List<List<List<Object>>> batchGet(List<String> ranges);

    /** Áp dụng các thay đổi trong một lần ghi (nguyên tử với Google Sheets batchUpdate). */
    void apply(List<Mutation> mutations);

    sealed interface Mutation permits Append, Update {
        String tab();
    }

    /** Thêm dòng vào cuối tab. Giá trị: String, Long hoặc null (ô trống). */
    record Append(String tab, List<Object> values) implements Mutation {
    }

    /** Ghi đè toàn bộ dòng số {@code rowNumber} (1 = tiêu đề). */
    record Update(String tab, int rowNumber, List<Object> values) implements Mutation {
    }

    static String quote(String tab) {
        return "'" + tab.replace("'", "''") + "'";
    }

    static String columnLetter(int index0) {
        StringBuilder sb = new StringBuilder();
        int n = index0 + 1;
        while (n > 0) {
            int rem = (n - 1) % 26;
            sb.insert(0, (char) ('A' + rem));
            n = (n - 1) / 26;
        }
        return sb.toString();
    }

    static int columnIndex(String letters) {
        int n = 0;
        for (char c : letters.toCharArray()) {
            n = n * 26 + (c - 'A' + 1);
        }
        return n - 1;
    }
}
