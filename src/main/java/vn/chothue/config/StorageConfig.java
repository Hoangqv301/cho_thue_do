package vn.chothue.config;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.GoogleSheetBackend;
import vn.chothue.sheet.LocalJsonBackend;
import vn.chothue.sheet.Schema;
import vn.chothue.sheet.SheetBackend;
import vn.chothue.service.AnhStore;

@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    @Bean
    Clock clock(AppProperties p) {
        return Clock.system(ZoneId.of(p.getTimezone()));
    }

    @Bean
    DataStore dataStore(AppProperties p, Clock clock) {
        SheetBackend backend;
        if (p.getSheets().isGoogle()) {
            backend = new GoogleSheetBackend(p.getSheets().getServiceAccountJson(), p.getSheets().getSpreadsheetId());
        } else {
            log.warn("Chưa cấu hình SHEET_ID / GOOGLE_SERVICE_ACCOUNT_JSON – dùng file cục bộ {}", p.getLocalDataFile());
            backend = new LocalJsonBackend(Path.of(p.getLocalDataFile()));
        }
        DataStore ds = new DataStore(backend, Schema.MAIN, Duration.ofSeconds(p.getSheets().getCacheSeconds()), clock);
        ds.init();
        return ds;
    }

    @Bean
    AnhStore anhStore(AppProperties p, Clock clock) {
        SheetBackend backend;
        if (p.getSheets().isGoogle()) {
            String id = p.getSheets().getImageSpreadsheetId();
            if (id.isBlank()) {
                log.warn("Chưa có IMAGE_SHEET_ID – ảnh sẽ lưu chung file Sheet dữ liệu (nên tách riêng, mục 5.2)");
                id = p.getSheets().getSpreadsheetId();
            }
            backend = new GoogleSheetBackend(p.getSheets().getServiceAccountJson(), id);
        } else {
            backend = new LocalJsonBackend(Path.of(p.getLocalImageFile()));
        }
        backend.ensureTab(Schema.ANH);
        return new AnhStore(backend, clock);
    }
}
