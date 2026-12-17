package com.pawcare.dto;

import com.pawcare.entity.RescheduleLog;
import java.util.List;

public record RescheduleHistoryResponse(
    Long stayId, int rescheduleCount, int totalFee, List<RescheduleLog> history) {}

