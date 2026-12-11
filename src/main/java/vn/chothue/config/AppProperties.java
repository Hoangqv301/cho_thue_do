package vn.chothue.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cấu hình lấy từ biến môi trường (xem application.properties và README). */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String timezone = "Asia/Ho_Chi_Minh";
    private String baseUrl = "";
    private String cronSecret = "";
    private boolean seedDemo;
    private String localDataFile = "data/local-db.json";
    private String localImageFile = "data/local-anh.json";
    private final Admin admin = new Admin();
    private final Sheets sheets = new Sheets();
    private final Zalo zalo = new Zalo();
    private final Email email = new Email();

    public static class Admin {
        private String username = "admin";
        private String password = "";
        private String rememberMeKey = "";

        public String getUsername() { return username; }
        public void setUsername(String v) { username = v; }
        public String getPassword() { return password; }
        public void setPassword(String v) { password = v; }
        public String getRememberMeKey() { return rememberMeKey; }
        public void setRememberMeKey(String v) { rememberMeKey = v; }
    }

    public static class Sheets {
        private String spreadsheetId = "";
        private String imageSpreadsheetId = "";
        private String serviceAccountJson = "";
        private int cacheSeconds = 60;

        public String getSpreadsheetId() { return spreadsheetId; }
        public void setSpreadsheetId(String v) { spreadsheetId = v; }
        public String getImageSpreadsheetId() { return imageSpreadsheetId; }
        public void setImageSpreadsheetId(String v) { imageSpreadsheetId = v; }
        public String getServiceAccountJson() { return serviceAccountJson; }
        public void setServiceAccountJson(String v) { serviceAccountJson = v; }
        public int getCacheSeconds() { return cacheSeconds; }
        public void setCacheSeconds(int v) { cacheSeconds = v; }

        public boolean isGoogle() {
            return !spreadsheetId.isBlank() && !serviceAccountJson.isBlank();
        }
    }

    public static class Zalo {
        private String botToken = "";
        private String apiBase = "https://bot-api.zaloplatforms.com";

        public String getBotToken() { return botToken; }
        public void setBotToken(String v) { botToken = v; }
        public String getApiBase() { return apiBase; }
        public void setApiBase(String v) { apiBase = v; }
    }

    public static class Email {
        private String resendApiKey = "";
        private String from = "";

        public String getResendApiKey() { return resendApiKey; }
        public void setResendApiKey(String v) { resendApiKey = v; }
        public String getFrom() { return from; }
        public void setFrom(String v) { from = v; }
    }

    public String getTimezone() { return timezone; }
    public void setTimezone(String v) { timezone = v; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String v) { baseUrl = v; }
    public String getCronSecret() { return cronSecret; }
    public void setCronSecret(String v) { cronSecret = v; }
    public boolean isSeedDemo() { return seedDemo; }
    public void setSeedDemo(boolean v) { seedDemo = v; }
    public String getLocalDataFile() { return localDataFile; }
    public void setLocalDataFile(String v) { localDataFile = v; }
    public String getLocalImageFile() { return localImageFile; }
    public void setLocalImageFile(String v) { localImageFile = v; }
    public Admin getAdmin() { return admin; }
    public Sheets getSheets() { return sheets; }
    public Zalo getZalo() { return zalo; }
    public Email getEmail() { return email; }
}
