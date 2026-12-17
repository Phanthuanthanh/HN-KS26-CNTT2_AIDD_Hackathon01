package com.pawcare.controller;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleHistoryResponse;
import com.pawcare.dto.RescheduleRequest;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.entity.Stay;
import com.pawcare.service.StayService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stays")
public class StayController {

  private final StayService stayService;

  public StayController(StayService stayService) {
    this.stayService = stayService;
  }

  @GetMapping
  public List<Stay> listStays(
      @RequestParam(required = false) String petName,
      @RequestParam(required = false) String status) {
    return stayService.listStays(petName, status);
  }

  @PostMapping
  public ResponseEntity<Stay> createStay(@RequestBody(required = false) CreateStayRequest req) {
    Stay created = stayService.createStay(req);
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @PostMapping("/{id}/cancel")
  public Stay cancelStay(@PathVariable Long id) {
    return stayService.cancelStay(id);
  }

  @PostMapping("/{id}/reschedule")
  public RescheduleResponse rescheduleStay(
      @PathVariable Long id, @RequestBody(required = false) RescheduleRequest req) {
    return stayService.rescheduleStay(id, req);
  }

  @GetMapping("/{id}/reschedule-history")
  public RescheduleHistoryResponse getRescheduleHistory(@PathVariable Long id) {
    return stayService.getRescheduleHistory(id);
  }

  @PostMapping("/{id}/complete")
  public Stay completeStay(
      @PathVariable Long id, @RequestBody(required = false) CompleteStayRequest req) {
    return stayService.completeStay(id, req);
  }
}

