package vn.chothue.service;

/** Lỗi nghiệp vụ, thông báo hiển thị thẳng cho người dùng. */
public class NghiepVuException extends RuntimeException {

    public NghiepVuException(String message) {
        super(message);
    }
}
