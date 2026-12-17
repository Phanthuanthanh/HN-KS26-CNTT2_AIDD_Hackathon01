package com.pawcare.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "stays")
public class Stay {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "pet_name", nullable = false, length = 100)
  private String petName;

  @Column(name = "owner_name", nullable = false, length = 100)
  private String ownerName;

  @Enumerated(EnumType.STRING)
  @Column(name = "kennel_type", nullable = false, length = 10)
  private KennelType kennelType;

  @Column(name = "check_in_date", nullable = false)
  private LocalDate checkInDate;

  @Column(name = "nights", nullable = false)
  private int nights;

  @Column(name = "total_price", nullable = false)
  private int totalPrice;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private StayStatus status = StayStatus.BOOKED;

  @Column(name = "reschedule_count", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 0")
  private int rescheduleCount = 0;

  @Column(name = "total_fee", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 0")
  private int totalFee = 0;

  @Column(name = "discount", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 0")
  private int discount = 0;

  @Column(name = "final_amount", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 0")
  private int finalAmount = 0;

  public Stay() {}

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getPetName() {
    return petName;
  }

  public void setPetName(String petName) {
    this.petName = petName;
  }

  public String getOwnerName() {
    return ownerName;
  }

  public void setOwnerName(String ownerName) {
    this.ownerName = ownerName;
  }

  public KennelType getKennelType() {
    return kennelType;
  }

  public void setKennelType(KennelType kennelType) {
    this.kennelType = kennelType;
  }

  public LocalDate getCheckInDate() {
    return checkInDate;
  }

  public void setCheckInDate(LocalDate checkInDate) {
    this.checkInDate = checkInDate;
  }

  public int getNights() {
    return nights;
  }

  public void setNights(int nights) {
    this.nights = nights;
  }

  public int getTotalPrice() {
    return totalPrice;
  }

  public void setTotalPrice(int totalPrice) {
    this.totalPrice = totalPrice;
  }

  public StayStatus getStatus() {
    return status;
  }

  public void setStatus(StayStatus status) {
    this.status = status;
  }

  public int getRescheduleCount() {
    return rescheduleCount;
  }

  public void setRescheduleCount(int rescheduleCount) {
    this.rescheduleCount = rescheduleCount;
  }

  public int getTotalFee() {
    return totalFee;
  }

  public void setTotalFee(int totalFee) {
    this.totalFee = totalFee;
  }

  public int getDiscount() {
    return discount;
  }

  public void setDiscount(int discount) {
    this.discount = discount;
  }

  public int getFinalAmount() {
    return finalAmount;
  }

  public void setFinalAmount(int finalAmount) {
    this.finalAmount = finalAmount;
  }
}

