package com.booknest.dto;

public class MemberReportItem {
  private final Long memberId;
  private final String memberName;
  private final int returnedCount;
  private final int lateCount;
  private final int totalFine;

  public MemberReportItem(
      Long memberId,
      String memberName,
      int returnedCount,
      int lateCount,
      int totalFine) {
    this.memberId = memberId;
    this.memberName = memberName;
    this.returnedCount = returnedCount;
    this.lateCount = lateCount;
    this.totalFine = totalFine;
  }

  public Long getMemberId() { return memberId; }
  public String getMemberName() { return memberName; }
  public int getReturnedCount() { return returnedCount; }
  public int getLateCount() { return lateCount; }
  public int getTotalFine() { return totalFine; }
}
