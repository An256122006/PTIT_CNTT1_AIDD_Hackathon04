package com.booknest.service;

import com.booknest.dto.CreateLoanRequest;
import com.booknest.exception.ApiException;
import com.booknest.model.Book;
import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import com.booknest.model.Member;
import com.booknest.repository.BookRepository;
import com.booknest.repository.LoanRepository;
import com.booknest.repository.MemberRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class LoanService {
  public static final int LOAN_DAYS = 14;
  public static final int MAX_ACTIVE_LOANS = 3;
  public static final int HOLD_DAYS = 2;
  private static final List<LoanStatus> ACTIVE_STATUSES = List.of(LoanStatus.RESERVED, LoanStatus.BORROWED);

  private final LoanRepository loanRepository;
  private final BookRepository bookRepository;
  private final MemberRepository memberRepository;
  private final String configuredToday;

  public LoanService(
      LoanRepository loanRepository,
      BookRepository bookRepository,
      MemberRepository memberRepository,
      @Value("${booknest.today:2026-12-22}") String configuredToday) {
    this.loanRepository = loanRepository;
    this.bookRepository = bookRepository;
    this.memberRepository = memberRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<Book> listBooks() {
    return bookRepository.findAllByOrderByIdAsc();
  }

  public List<Member> listMembers() {
    return memberRepository.findAllByOrderByIdAsc();
  }

  public List<Loan> listLoans(String statusFilter, String keywordFilter, String memberIdFilter) {
    LoanStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = LoanStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    Long memberId = null;
    if (memberIdFilter != null && !memberIdFilter.isEmpty()) {
      if (!memberIdFilter.matches("^[1-9]\\d{0,17}$")) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "memberId must be a positive whole number");
      }
      memberId = Long.parseLong(memberIdFilter);
      if (!memberRepository.existsById(memberId)) {
        throw new ApiException(HttpStatus.NOT_FOUND, "Member not found");
      }
    }

    String normalizedKeyword = keywordFilter == null ? "" : keywordFilter.trim().toLowerCase(Locale.ROOT);

    List<Loan> loans = loanRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final LoanStatus targetStatus = status;
      loans = loans.stream().filter(l -> l.getStatus() == targetStatus).toList();
    }
    if (!normalizedKeyword.isEmpty()) {
      loans = loans.stream()
          .filter(l -> l.getBook().getTitle().toLowerCase(Locale.ROOT).contains(normalizedKeyword))
          .toList();
    }
    if (memberId != null) {
      final Long targetMemberId = memberId;
      loans = loans.stream().filter(l -> l.getMember().getId().equals(targetMemberId)).toList();
    }
    return loans;
  }

  private Loan findLoan(Long loanId) {
    return loanRepository.findById(loanId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Loan not found"));
  }

  public Loan createLoan(CreateLoanRequest request) {
    if (request == null || request.getMemberId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "memberId is required");
    }
    if (request.getBookId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "bookId is required");
    }
    LocalDate borrowDate = parseStrictDate(request.getBorrowDate(), "borrowDate");
    if (borrowDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "borrowDate cannot be in the past");
    }
    Member member = memberRepository.findById(request.getMemberId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Member not found"));
    Book book = bookRepository.findById(request.getBookId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Book not found"));
    if (loanRepository.countByMemberIdAndStatusIn(member.getId(), ACTIVE_STATUSES) >= MAX_ACTIVE_LOANS) {
      throw new ApiException(HttpStatus.CONFLICT, "A member holds at most 3 loans (RESERVED or BORROWED)");
    }

    Loan loan = new Loan();
    loan.setBook(book);
    loan.setMember(member);
    loan.setBorrowDate(borrowDate);
    loan.setDueDate(borrowDate.plusDays(LOAN_DAYS));
    loan.setStatus(LoanStatus.RESERVED);
    return loanRepository.save(loan);
  }

  public Loan pickUpLoan(Long loanId) {
    Loan loan = findLoan(loanId);
    if (loan.getStatus() != LoanStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED loans can be picked up");
    }
    LocalDate today = getToday();
    LocalDate lastHoldDay = loan.getBorrowDate().plusDays(HOLD_DAYS);
    if (today.isBefore(loan.getBorrowDate()) || today.isAfter(lastHoldDay)) {
      throw new ApiException(HttpStatus.CONFLICT, "Pick-up is only allowed from borrowDate to borrowDate + 2 days");
    }
    loan.setStatus(LoanStatus.BORROWED);
    return loanRepository.save(loan);
  }
}
