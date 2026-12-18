package com.booknest.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.booknest.dto.MemberReportItem;
import com.booknest.exception.ApiException;
import com.booknest.model.Book;
import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import com.booknest.model.Member;
import com.booknest.model.RenewalLog;
import com.booknest.repository.BookRepository;
import com.booknest.repository.LoanRepository;
import com.booknest.repository.MemberRepository;
import com.booknest.repository.RenewalLogRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {
  @Mock private LoanRepository loanRepository;
  @Mock private BookRepository bookRepository;
  @Mock private MemberRepository memberRepository;
  @Mock private RenewalLogRepository renewalLogRepository;

  private LoanService loanService;

  @BeforeEach
  void setUp() {
    loanService = new LoanService(
        loanRepository,
        bookRepository,
        memberRepository,
        renewalLogRepository,
        "2026-12-22");
  }

  private Book makeBook(Long id, String title, int price, int dailyFine) {
    Book book = new Book();
    book.setId(id);
    book.setTitle(title);
    book.setAuthor("Author");
    book.setPrice(price);
    book.setDailyFine(dailyFine);
    return book;
  }

  private Member makeMember(Long id, String fullName, int points) {
    Member member = new Member();
    member.setId(id);
    member.setFullName(fullName);
    member.setPoints(points);
    return member;
  }

  private Loan makeLoan(Long id, Book book, Member member, LocalDate borrowDate, LocalDate dueDate, LoanStatus status) {
    Loan loan = new Loan();
    loan.setId(id);
    loan.setBook(book);
    loan.setMember(member);
    loan.setBorrowDate(borrowDate);
    loan.setDueDate(dueDate);
    loan.setStatus(status);
    return loan;
  }

  // --- Shared late fine formula ---

  @Test
  void calculateLateFine_followsTieredRatesAndBookPriceCap() {
    assertEquals(0, LoanService.calculateLateFine(4000, 100000, 0));
    assertEquals(0, LoanService.calculateLateFine(4000, 100000, -2));
    assertEquals(12000, LoanService.calculateLateFine(4000, 100000, 3));
    assertEquals(20000, LoanService.calculateLateFine(4000, 100000, 4));
    assertEquals(28000, LoanService.calculateLateFine(4000, 100000, 5));
    // 22 days late on The Alchemist (dailyFine 3000, price 79000): 3*3000 + 19*6000 = 123000 -> capped at 79000
    assertEquals(79000, LoanService.calculateLateFine(3000, 79000, 22));
  }

  // --- 4.1 Search, Member Filter, Pickup ---

  @Test
  void listLoans_searchCaseInsensitiveTrimmedAndCombinedWithMemberAndStatus() {
    Book hp = makeBook(3L, "Harry Potter and the Chamber of Secrets", 150000, 5000);
    Book cleanCode = makeBook(5L, "Clean Code", 320000, 10000);
    Member m1 = makeMember(1L, "Nguyen Thu Trang", 40);
    Member m2 = makeMember(2L, "Le Minh Khoa", 15);

    Loan l1 = makeLoan(1L, hp, m1, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 5), LoanStatus.RESERVED);
    Loan l2 = makeLoan(2L, cleanCode, m2, LocalDate.of(2026, 12, 24), LocalDate.of(2027, 1, 7), LoanStatus.RESERVED);
    Loan l3 = makeLoan(3L, hp, m2, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 24), LoanStatus.BORROWED);

    when(loanRepository.findAllByOrderByIdAsc()).thenReturn(List.of(l1, l2, l3));
    when(memberRepository.existsById(2L)).thenReturn(true);

    assertEquals(2, loanService.listLoans(null, "harry", null).size());
    assertEquals(1, loanService.listLoans(null, "  Clean Code  ", null).size());
    assertEquals(3, loanService.listLoans(null, "   ", null).size());

    List<Loan> combined = loanService.listLoans("BORROWED", "  HARRY ", "2");
    assertEquals(1, combined.size());
    assertEquals(3L, combined.get(0).getId());
  }

  @Test
  void listLoans_rejectsInvalidOrMissingMemberId() {
    for (String bad : List.of("0", "-1", "1.5", "abc", " 1 ", "   ")) {
      ApiException ex = assertThrows(ApiException.class, () -> loanService.listLoans(null, null, bad));
      assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus(), "Expected 400 for memberId=" + bad);
    }

    when(memberRepository.existsById(999L)).thenReturn(false);
    ApiException notFound = assertThrows(ApiException.class, () -> loanService.listLoans(null, null, "999"));
    assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
  }

  @Test
  void pickUpLoan_enforcesStatusAndThreeDayHoldWindow() {
    Book book = makeBook(3L, "Harry Potter", 150000, 5000);
    Member member = makeMember(1L, "Member", 10);

    // Day 1 of hold (borrowDate == TODAY == 2026-12-22) -> allowed
    Loan day1 = makeLoan(1L, book, member, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 5), LoanStatus.RESERVED);
    when(loanRepository.findById(1L)).thenReturn(Optional.of(day1));
    when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    Loan picked1 = loanService.pickUpLoan(1L);
    assertEquals(LoanStatus.BORROWED, picked1.getStatus());
    assertEquals(LocalDate.of(2026, 12, 22), picked1.getBorrowDate());
    assertEquals(LocalDate.of(2027, 1, 5), picked1.getDueDate());

    // Day 3 of hold (borrowDate == 2026-12-20, borrowDate + 2 == 2026-12-22 == TODAY) -> allowed
    Loan day3 = makeLoan(4L, book, member, LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 3), LoanStatus.RESERVED);
    when(loanRepository.findById(4L)).thenReturn(Optional.of(day3));
    Loan picked4 = loanService.pickUpLoan(4L);
    assertEquals(LoanStatus.BORROWED, picked4.getStatus());

    // Before borrowDate -> 409
    Loan future = makeLoan(2L, book, member, LocalDate.of(2026, 12, 24), LocalDate.of(2027, 1, 7), LoanStatus.RESERVED);
    when(loanRepository.findById(2L)).thenReturn(Optional.of(future));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(2L)).getStatus());

    // Expired hold (borrowDate == 2026-12-18, last hold 2026-12-20 < 2026-12-22) -> 409
    Loan expired = makeLoan(3L, book, member, LocalDate.of(2026, 12, 18), LocalDate.of(2027, 1, 1), LoanStatus.RESERVED);
    when(loanRepository.findById(3L)).thenReturn(Optional.of(expired));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(3L)).getStatus());

    // Wrong status -> 409
    Loan alreadyBorrowed = makeLoan(5L, book, member, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 5), LoanStatus.BORROWED);
    when(loanRepository.findById(5L)).thenReturn(Optional.of(alreadyBorrowed));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(5L)).getStatus());

    // Not found -> 404
    when(loanRepository.findById(999L)).thenReturn(Optional.empty());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> loanService.pickUpLoan(999L)).getStatus());
  }

  // --- 4.2 Renewal & History ---

  @Test
  void renewLoan_notOverdue_updatesDueDateAndRecordsOldDueDate() {
    Book book = makeBook(2L, "How to Win Friends", 86000, 3000);
    Member member = makeMember(1L, "Nguyen Thu Trang", 40);
    Loan loan = makeLoan(5L, book, member, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 24), LoanStatus.BORROWED);

    when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
    when(loanRepository.findByMemberIdAndStatus(1L, LoanStatus.BORROWED)).thenReturn(List.of(loan));
    when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(5L)).thenReturn(List.of());

    Map<String, Object> result = loanService.renewLoan(5L, 3);
    assertEquals(0, result.get("fine"));
    assertEquals(LocalDate.of(2026, 12, 27), loan.getDueDate());
    assertEquals(1, loan.getRenewalCount());
    assertEquals(3, loan.getRenewedDays());
    assertEquals(0, loan.getRenewalFine());

    ArgumentCaptor<RenewalLog> captor = ArgumentCaptor.forClass(RenewalLog.class);
    verify(renewalLogRepository).save(captor.capture());
    RenewalLog log = captor.getValue();
    assertEquals(LocalDate.of(2026, 12, 24), log.getOldDueDate());
    assertEquals(LocalDate.of(2026, 12, 27), log.getNewDueDate());
    assertEquals(3, log.getExtraDays());
    assertEquals(0, log.getFine());
    assertEquals(LocalDate.of(2026, 12, 22), log.getCreatedAt());
  }

  @Test
  void renewLoan_overdue3DaysAndOverdue5Days_calculatesCorrectFineAndNewDueDateFromToday() {
    Book book = makeBook(7L, "Harry Potter 3", 160000, 5000);
    Member member = makeMember(2L, "Le Minh Khoa", 15);

    // 3 days overdue: due 2026-12-19, today 2026-12-22 -> fine = 3 * 5000 = 15000, newDueDate = 12-22 + 7 = 12-29
    Loan overdue3 = makeLoan(6L, book, member, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 19), LoanStatus.BORROWED);
    when(loanRepository.findById(6L)).thenReturn(Optional.of(overdue3));
    when(loanRepository.findByMemberIdAndStatus(2L, LoanStatus.BORROWED)).thenReturn(List.of(overdue3));
    when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(6L)).thenReturn(List.of());

    Map<String, Object> res3 = loanService.renewLoan(6L, 7);
    assertEquals(15000, res3.get("fine"));
    assertEquals(LocalDate.of(2026, 12, 29), overdue3.getDueDate());
    assertEquals(15000, overdue3.getRenewalFine());

    // 5 days overdue: due 2026-12-17, today 2026-12-22 -> fine = 3*5000 + 2*10000 = 35000, newDueDate = 12-22 + 2 = 12-24
    Loan overdue5 = makeLoan(30L, book, member, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 17), LoanStatus.BORROWED);
    when(loanRepository.findById(30L)).thenReturn(Optional.of(overdue5));
    when(loanRepository.findByMemberIdAndStatus(2L, LoanStatus.BORROWED)).thenReturn(List.of(overdue5));
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(30L)).thenReturn(List.of());

    Map<String, Object> res5 = loanService.renewLoan(30L, 2);
    assertEquals(35000, res5.get("fine"));
    assertEquals(LocalDate.of(2026, 12, 24), overdue5.getDueDate());
  }

  @Test
  void renewLoan_enforcesQuotaExactly10AllowedAnd11Blocked_andMax2Renewals_andStatusAndOverdueLimits() {
    Book book = makeBook(3L, "HP", 150000, 5000);
    Member member = makeMember(3L, "Pham Bao Ngoc", 5);

    Loan loan9 = makeLoan(9L, book, member, LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 29), LoanStatus.BORROWED);
    loan9.setRenewalCount(2);
    loan9.setRenewedDays(7);

    Loan loan10 = makeLoan(10L, book, member, LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 26), LoanStatus.BORROWED);
    loan10.setRenewalCount(1); // 2nd renewal should still be allowed

    // Loan 9 at 2 renewals -> 3rd renewal blocked (409)
    when(loanRepository.findById(9L)).thenReturn(Optional.of(loan9));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(9L, 1)).getStatus());

    // Loan 10 with +4 days -> 7 + 4 = 11 > 10 -> 409
    when(loanRepository.findById(10L)).thenReturn(Optional.of(loan10));
    when(loanRepository.findByMemberIdAndStatus(3L, LoanStatus.BORROWED)).thenReturn(List.of(loan9, loan10));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(10L, 4)).getStatus());

    // Loan 10 with +3 days -> 7 + 3 = 10 == 10 -> ALLOWED, 2nd renewal succeeds
    when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(10L)).thenReturn(List.of());
    loanService.renewLoan(10L, 3);
    assertEquals(2, loan10.getRenewalCount());
    assertEquals(3, loan10.getRenewedDays());

    // Overdue 6 days -> 409
    Loan overdue6 = makeLoan(31L, book, member, LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 16), LoanStatus.BORROWED);
    when(loanRepository.findById(31L)).thenReturn(Optional.of(overdue6));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(31L, 1)).getStatus());

    // RESERVED / RETURNED / CANCELLED -> 409
    for (LoanStatus badStatus : List.of(LoanStatus.RESERVED, LoanStatus.RETURNED, LoanStatus.CANCELLED)) {
      Loan nonBorrowed = makeLoan(40L, book, member, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 5), badStatus);
      when(loanRepository.findById(40L)).thenReturn(Optional.of(nonBorrowed));
      assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(40L, 2)).getStatus());
    }

    // Invalid extraDays -> 400
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.renewLoan(10L, null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.renewLoan(10L, 0)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.renewLoan(10L, 8)).getStatus());
  }

  // --- 4.3 Return, Points, MINOR_DAMAGE, and Report ---

  @Test
  void returnLoan_goodCondition_onTime_late1To3_late4PlusWithFloor_andPriceCap() {
    when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(memberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    // On-time (due == TODAY): +10 points, 0 fine
    Member m1 = makeMember(1L, "Trang", 40);
    Book b2 = makeBook(2L, "Book", 86000, 3000);
    Loan onTime = makeLoan(20L, b2, m1, LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 22), LoanStatus.BORROWED);
    when(loanRepository.findById(20L)).thenReturn(Optional.of(onTime));
    Loan res1 = loanService.returnLoan(20L, "GOOD");
    assertEquals(LoanStatus.RETURNED, res1.getStatus());
    assertEquals(0, res1.getLateFine());
    assertEquals(0, res1.getDamageFee());
    assertEquals(10, res1.getPointsChange());
    assertEquals(50, m1.getPoints());
    assertEquals(LocalDate.of(2026, 12, 22), res1.getReturnedDate());

    // Late 3 days: fine = 15000, 0 points
    Member m2 = makeMember(2L, "Khoa", 15);
    Book b7 = makeBook(7L, "HP3", 160000, 5000);
    Loan late3 = makeLoan(6L, b7, m2, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 19), LoanStatus.BORROWED);
    when(loanRepository.findById(6L)).thenReturn(Optional.of(late3));
    Loan res2 = loanService.returnLoan(6L, "GOOD");
    assertEquals(15000, res2.getLateFine());
    assertEquals(0, res2.getPointsChange());
    assertEquals(15, m2.getPoints());

    // Late 7 days, member has 8 points -> points floor at 0, pointsChange = -8
    Member m5 = makeMember(5L, "Tam", 8);
    Book b6 = makeBook(6L, "The Little Prince", 45000, 3000);
    Loan late7 = makeLoan(7L, b6, m5, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), LoanStatus.BORROWED);
    when(loanRepository.findById(7L)).thenReturn(Optional.of(late7));
    Loan res3 = loanService.returnLoan(7L, "GOOD");
    assertEquals(33000, res3.getLateFine());
    assertEquals(-8, res3.getPointsChange());
    assertEquals(0, m5.getPoints());

    // Late 22 days -> fine capped at book price 79000
    Member m4 = makeMember(4L, "Huy", 25);
    Book b1 = makeBook(1L, "The Alchemist", 79000, 3000);
    Loan late22 = makeLoan(8L, b1, m4, LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 30), LoanStatus.BORROWED);
    when(loanRepository.findById(8L)).thenReturn(Optional.of(late22));
    Loan res4 = loanService.returnLoan(8L, "GOOD");
    assertEquals(79000, res4.getLateFine());
    assertEquals(-10, res4.getPointsChange());
    assertEquals(15, m4.getPoints());

    // After RETURNED -> renew and pickup both return 409
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(20L, 2)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(20L)).getStatus());
  }

  @Test
  void returnLoan_minorDamage_applies20PercentFeeAndPointsPenaltyWithFloor() {
    when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(memberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    // On-time MINOR_DAMAGE: loan #11 (Sapiens 240,000, member #5 with 8 pts) -> damageFee 48000, pointsChange -5 -> 3 pts
    Member m5 = makeMember(5L, "Vo Thanh Tam", 8);
    Book sapiens = makeBook(4L, "Sapiens", 240000, 8000);
    Loan loan11 = makeLoan(11L, sapiens, m5, LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 28), LoanStatus.BORROWED);
    when(loanRepository.findById(11L)).thenReturn(Optional.of(loan11));

    Loan returned = loanService.returnLoan(11L, "MINOR_DAMAGE");
    assertEquals(LoanStatus.RETURNED, returned.getStatus());
    assertEquals("MINOR_DAMAGE", returned.getReturnCondition());
    assertEquals(0, returned.getLateFine());
    assertEquals(48000, returned.getDamageFee());
    assertEquals(-5, returned.getPointsChange());
    assertEquals(3, m5.getPoints());

    // Late 7 days MINOR_DAMAGE when member has 3 pts -> rawDelta -15, clamped to 0 (pointsChange = -3)
    Book littlePrince = makeBook(6L, "The Little Prince", 45000, 3000);
    Loan loan7 = makeLoan(7L, littlePrince, m5, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), LoanStatus.BORROWED);
    when(loanRepository.findById(7L)).thenReturn(Optional.of(loan7));

    Loan returnedLate = loanService.returnLoan(7L, "MINOR_DAMAGE");
    assertEquals(33000, returnedLate.getLateFine());
    assertEquals(9000, returnedLate.getDamageFee());
    assertEquals(-3, returnedLate.getPointsChange());
    assertEquals(0, m5.getPoints());
  }

  @Test
  void returnLoan_rejectsInvalidConditionAndWrongStatus() {
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.returnLoan(5L, "BROKEN")).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.returnLoan(5L, "")).getStatus());

    Book book = makeBook(1L, "Book", 50000, 3000);
    Member member = makeMember(1L, "M", 10);
    Loan reserved = makeLoan(1L, book, member, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 5), LoanStatus.RESERVED);
    when(loanRepository.findById(1L)).thenReturn(Optional.of(reserved));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.returnLoan(1L, "GOOD")).getStatus());
  }

  @Test
  void getMemberReport_aggregatesSortedByMemberIdAndExcludesDamageFee() {
    Book b1 = makeBook(1L, "Book 1", 100000, 3000);
    Member m3 = makeMember(3L, "Pham Bao Ngoc", 5);
    Member m1 = makeMember(1L, "Nguyen Thu Trang", 40);

    Loan l17 = makeLoan(17L, b1, m3, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 12, 3), LoanStatus.RETURNED);
    l17.setRenewalFine(16000);
    l17.setLateFine(40000);
    l17.setDamageFee(20000); // Must NOT be included in report totalFine
    l17.setReturnedDate(LocalDate.of(2026, 12, 7));

    Loan l16 = makeLoan(16L, b1, m1, LocalDate.of(2026, 11, 28), LocalDate.of(2026, 12, 12), LoanStatus.RETURNED);
    l16.setRenewalFine(0);
    l16.setLateFine(0);
    l16.setDamageFee(15000);
    l16.setReturnedDate(LocalDate.of(2026, 12, 12)); // Returned ON dueDate -> NOT late

    when(loanRepository.findByStatusAndReturnedDateBetweenOrderByIdAsc(
        LoanStatus.RETURNED, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 21)))
        .thenReturn(List.of(l17, l16));

    Map<String, Object> report = loanService.getMemberReport("2026-12-01", "2026-12-21");
    @SuppressWarnings("unchecked")
    List<MemberReportItem> members = (List<MemberReportItem>) report.get("members");
    assertEquals(2, members.size());

    // Sorted by memberId ascending: member 1 then member 3
    assertEquals(1L, members.get(0).getMemberId());
    assertEquals(1, members.get(0).getReturnedCount());
    assertEquals(0, members.get(0).getLateCount());
    assertEquals(0, members.get(0).getTotalFine());

    assertEquals(3L, members.get(1).getMemberId());
    assertEquals(1, members.get(1).getReturnedCount());
    assertEquals(1, members.get(1).getLateCount());
    assertEquals(56000, members.get(1).getTotalFine());
  }

  @Test
  void getMemberReport_rejectsInvalidDatesOrRange() {
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.getMemberReport(null, "2026-12-21")).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.getMemberReport("2026-12-01", null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.getMemberReport("2026-02-30", "2026-12-21")).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.getMemberReport("2026/12/01", "2026-12-21")).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> loanService.getMemberReport("2026-12-22", "2026-12-01")).getStatus());
  }
}
