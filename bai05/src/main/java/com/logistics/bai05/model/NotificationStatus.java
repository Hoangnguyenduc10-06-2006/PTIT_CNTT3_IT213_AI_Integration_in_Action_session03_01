package com.logistics.bai05.model;

public enum NotificationStatus {
    PENDING,       // Đang chờ phát cảnh báo
    SUCCESS,       // Phát cảnh báo thành công ra Console
    FAILED,        // Phát cảnh báo thất bại (Lỗi thiết bị/Giao tiếp) nhưng dữ liệu vẫn được lưu DB
    NOT_REQUIRED   // Không yêu cầu cảnh báo (Sự cố mức LOW/MEDIUM)
}
