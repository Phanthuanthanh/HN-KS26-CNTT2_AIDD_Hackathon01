package com.pawcare.service;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleHistoryResponse;
import com.pawcare.dto.RescheduleRequest;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.entity.KennelType;
import com.pawcare.entity.RescheduleLog;
import com.pawcare.entity.Stay;
import com.pawcare.entity.StayStatus;
import com.pawcare.exception.ApiException;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {

  public static final int MAX_CAPACITY_PER_TYPE = 4;
  public static final int MAX_RESCHEDULES = 2;
  private static final int MIN_NIGHTS = 1;
  private static final int MAX_NIGHTS = 30;
  private static final long MAX_PAW10_DISCOUNT = 100_000L;

  private final StayRepository stayRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final LocalDate today;

  public StayService(
      StayRepository stayRepository,
      RescheduleLogRepository rescheduleLogRepository,
      @Value("${pawcare.today:2026-12-20}") String configuredToday) {
    this.stayRepository = stayRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.today = DateParser.parseStrict(configuredToday, "pawcare.today");
  }

  public List<Stay> listStays(String rawPetName, String rawStatus) {
    String petName =
        (rawPetName == null || rawPetName.trim().isEmpty())
            ? null
            : rawPetName.trim().toLowerCase();

    StayStatus status = null;
    if (rawStatus != null && !rawStatus.trim().isEmpty()) {
      try {
        status = StayStatus.valueOf(rawStatus.trim());
      } catch (IllegalArgumentException ex) {
        throw new ApiException(
            HttpStatus.BAD_REQUEST, "status must be one of BOOKED, CANCELLED, COMPLETED");
      }
    }

    return stayRepository.searchStays(petName, status);
  }

  @Transactional
  public Stay createStay(CreateStayRequest req) {
    if (req == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required");
    }

    String petName = requireNonBlank(req.petName(), "petName");
    String ownerName = requireNonBlank(req.ownerName(), "ownerName");
    KennelType kennelType = parseKennelType(req.kennelType());
    LocalDate checkInDate = DateParser.parseStrict(req.checkInDate(), "checkInDate");
    if (checkInDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "checkInDate must not be before TODAY");
    }
    int nights = parseNights(req.nights());

    long used =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            checkInDate, kennelType, StayStatus.BOOKED);
    if (used >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Capacity full for " + kennelType + " kennels on " + checkInDate);
    }

    Stay stay = new Stay();
    stay.setPetName(petName);
    stay.setOwnerName(ownerName);
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(nights);
    stay.setTotalPrice(kennelType.getPricePerNight() * nights);
    stay.setStatus(StayStatus.BOOKED);
    return stayRepository.save(stay);
  }

  @Transactional
  public Stay cancelStay(Long stayId) {
    Stay stay = findStayOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  @Transactional
  public RescheduleResponse rescheduleStay(Long stayId, RescheduleRequest req) {
    Stay stay = findStayOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }

    long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());
    if (daysBefore < 0) {
      throw new ApiException(
          HttpStatus.CONFLICT, "Cannot reschedule a stay past its check-in date");
    }

    if (stay.getRescheduleCount() >= MAX_RESCHEDULES) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit reached");
    }

    String rawNewDate = req == null ? null : req.newDate();
    LocalDate newDate = DateParser.parseStrict(rawNewDate, "newDate");
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must not be before TODAY");
    }
    if (newDate.equals(stay.getCheckInDate())) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "newDate must differ from current checkInDate");
    }

    long used =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            newDate, stay.getKennelType(), StayStatus.BOOKED);
    if (used >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Capacity full for " + stay.getKennelType() + " kennels on " + newDate);
    }

    int fee = calculateRescheduleFee(daysBefore, stay.getTotalPrice());
    LocalDate oldDate = stay.getCheckInDate();

    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);
    stayRepository.save(stay);

    RescheduleLog log =
        new RescheduleLog(stay.getId(), oldDate, newDate, (int) daysBefore, fee, today);
    rescheduleLogRepository.save(log);

    List<RescheduleLog> history = rescheduleLogRepository.findByStayIdOrderByIdAsc(stay.getId());
    return new RescheduleResponse(stay, fee, history);
  }

  public RescheduleHistoryResponse getRescheduleHistory(Long stayId) {
    Stay stay = findStayOrThrow(stayId);
    List<RescheduleLog> history = rescheduleLogRepository.findByStayIdOrderByIdAsc(stay.getId());
    return new RescheduleHistoryResponse(
        stay.getId(), stay.getRescheduleCount(), stay.getTotalFee(), history);
  }

  @Transactional
  public Stay completeStay(Long stayId, CompleteStayRequest req) {
    Stay stay = findStayOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }

    String code = (req == null || req.loyaltyCode() == null) ? "" : req.loyaltyCode().trim();
    int discount = 0;
    if (!code.isEmpty()) {
      if (!"PAW10".equals(code)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyalty code");
      }
      if (stay.getNights() < 2) {
        throw new ApiException(
            HttpStatus.BAD_REQUEST, "PAW10 requires at least 2 nights");
      }
      discount = (int) Math.min(MAX_PAW10_DISCOUNT, Math.round(stay.getTotalPrice() * 0.10));
    }

    int finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount;
    stay.setDiscount(discount);
    stay.setFinalAmount(finalAmount);
    stay.setStatus(StayStatus.COMPLETED);
    return stayRepository.save(stay);
  }

  private Stay findStayOrThrow(Long stayId) {
    return stayRepository
        .findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
  }

  private static String requireNonBlank(String value, String fieldName) {
    if (value == null || value.trim().isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must not be empty");
    }
    return value.trim();
  }

  private static KennelType parseKennelType(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType is required");
    }
    try {
      return KennelType.valueOf(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
  }

  private static int parseNights(BigDecimal rawNights) {
    if (rawNights == null || rawNights.stripTrailingZeros().scale() > 0) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "nights must be an integer between 1 and 30");
    }
    try {
      int nights = rawNights.intValueExact();
      if (nights < MIN_NIGHTS || nights > MAX_NIGHTS) {
        throw new ApiException(
            HttpStatus.BAD_REQUEST, "nights must be an integer between 1 and 30");
      }
      return nights;
    } catch (ArithmeticException ex) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, "nights must be an integer between 1 and 30");
    }
  }

  private static int calculateRescheduleFee(long daysBefore, int totalPrice) {
    if (daysBefore >= 3) {
      return 0;
    }
    if (daysBefore >= 1) {
      return (int) Math.round(totalPrice * 0.15);
    }
    return (int) Math.round(totalPrice * 0.30);
  }
}

