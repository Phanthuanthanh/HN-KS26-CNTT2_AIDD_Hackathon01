package com.pawcare.dto;

import java.math.BigDecimal;

public record CreateStayRequest(
    String petName,
    String ownerName,
    String kennelType,
    String checkInDate,
    BigDecimal nights) {}

