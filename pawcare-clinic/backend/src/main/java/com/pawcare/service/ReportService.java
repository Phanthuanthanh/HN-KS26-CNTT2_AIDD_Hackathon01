package com.pawcare.service;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.dto.DailyReportResponse.CapacitySummary;
import com.pawcare.dto.DailyReportResponse.KennelCapacity;
import com.pawcare.dto.DailyReportResponse.RevenueSummary;
import com.pawcare.entity.KennelType;
import com.pawcare.entity.Stay;
import com.pawcare.entity.StayStatus;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ReportService {

  private final StayRepository stayRepository;

  public ReportService(StayRepository stayRepository) {
    this.stayRepository = stayRepository;
  }

  public DailyReportResponse getDailyReport(String rawDate) {
    LocalDate date = DateParser.parseStrict(rawDate, "date");

    long smallUsed =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            date, KennelType.SMALL, StayStatus.BOOKED);
    long largeUsed =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            date, KennelType.LARGE, StayStatus.BOOKED);

    int max = StayService.MAX_CAPACITY_PER_TYPE;
    CapacitySummary capacity =
        new CapacitySummary(
            new KennelCapacity(smallUsed, Math.max(0, max - smallUsed), max),
            new KennelCapacity(largeUsed, Math.max(0, max - largeUsed), max));

    List<Stay> completed = stayRepository.findByCheckInDateAndStatus(date, StayStatus.COMPLETED);
    long grossRevenue = 0;
    long totalRescheduleFee = 0;
    long totalDiscount = 0;
    long netRevenue = 0;
    for (Stay stay : completed) {
      grossRevenue += stay.getTotalPrice();
      totalRescheduleFee += stay.getTotalFee();
      totalDiscount += stay.getDiscount();
      netRevenue += stay.getFinalAmount();
    }

    RevenueSummary revenue =
        new RevenueSummary(
            completed.size(), grossRevenue, totalRescheduleFee, totalDiscount, netRevenue);

    return new DailyReportResponse(date, capacity, revenue);
  }
}

