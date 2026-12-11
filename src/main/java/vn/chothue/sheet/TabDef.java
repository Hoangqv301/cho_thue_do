package vn.chothue.sheet;

import java.util.List;
import java.util.Set;

/**
 * Định nghĩa một tab trong Google Sheet.
 *
 * @param name      tên tab
 * @param keyColumn cột khóa (thường là "Ma")
 * @param prefix    tiền tố mã do backend sinh, ví dụ "DT" -> DT-000123 (null = không tự sinh)
 * @param columns   tên các cột (dòng 1); backend ánh xạ theo tên nên thứ tự trong Sheet không quan trọng
 * @param numeric   các cột ghi dưới dạng số (tiền, số lượng)
 */
public record TabDef(String name, String keyColumn, String prefix, List<String> columns, Set<String> numeric) {

    public boolean hasColumn(String col) {
        return columns.contains(col);
    }
}
