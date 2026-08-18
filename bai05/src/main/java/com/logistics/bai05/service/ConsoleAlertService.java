package com.logistics.bai05.service;

import com.logistics.bai05.entity.IncidentReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ConsoleAlertService {

    private static final Logger log = LoggerFactory.getLogger(ConsoleAlertService.class);

    /**
     * Tự động kích hoạt tiến trình phát Cảnh báo đỏ khẩn cấp ra Console Log cho nhân viên tổng kho.
     * @param report Thông tin sự cố đã lưu DB ở Phase 1
     * @param simulateError Flag hỗ trợ mô phỏng sự cố thiết bị/dịch vụ cảnh báo bận
     */
    public void sendEmergencyAlert(IncidentReport report, boolean simulateError) {
        if (simulateError) {
            log.error("🔴 [ALERT SERVICE FAILURE] Dispatcher Console Alert hardware bus / signal lost for Order: {}", report.getOrderCode());
            throw new RuntimeException("ConsoleAlertService error: Emergency Alert Signal Transmitter Device Busy / Timeout!");
        }

        // In khung cảnh báo đỏ nổi bật ra Console Log
        log.warn("=========================================================================================");
        log.warn("🚨🚨🚨 RED ALERT: EMERGENCY INCIDENT DETECTED (HIGH/CRITICAL) 🚨🚨🚨");
        log.warn("-----------------------------------------------------------------------------------------");
        log.warn("  Mã Đơn Hàng     : {}", report.getOrderCode());
        log.warn("  Biển Số Xe      : {}", report.getLicensePlate());
        log.warn("  Mức Độ Khẩn Cấp : {}", report.getUrgency());
        log.warn("  Loại Sự Cố      : {}", report.getIncidentType());
        log.warn("  Mô Tả Sự Cố     : {}", report.getDescription());
        log.warn("  Thời Gian Báo   : {}", report.getReportTime());
        log.warn("-----------------------------------------------------------------------------------------");
        log.warn("⚠️ THÔNG BÁO ĐÃ ĐƯỢC CHUYỂN TỚI MÀN HÌNH ĐIỀU HÀNH TỔNG KHO THEO DÕI NGAY LẬP TỨC!");
        log.warn("=========================================================================================");
    }
}
