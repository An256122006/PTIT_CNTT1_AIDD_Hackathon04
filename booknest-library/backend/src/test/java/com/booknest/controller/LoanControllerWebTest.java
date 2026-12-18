package com.booknest.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.booknest.exception.ApiException;
import com.booknest.exception.GlobalExceptionHandler;
import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import com.booknest.service.LoanService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {LoanController.class, ReportController.class})
@Import(GlobalExceptionHandler.class)
class LoanControllerWebTest {
  @Autowired private MockMvc mockMvc;
  @MockBean private LoanService loanService;

  @Test
  void renewLoan_rejectsNonIntegerJsonExtraDays() throws Exception {
    when(loanService.renewLoan(5L, null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "extraDays must be a whole number from 1 to 7"));

    for (String payload : List.of("{\"extraDays\":2.5}", "{\"extraDays\":\"3\"}", "{\"extraDays\":\"abc\"}", "{}")) {
      mockMvc.perform(post("/api/loans/5/renew")
              .contentType(MediaType.APPLICATION_JSON)
              .content(payload))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error").exists());
    }
  }

  @Test
  void renewLoan_acceptsStrictIntegerExtraDays() throws Exception {
    Loan loan = new Loan();
    loan.setId(5L);
    loan.setStatus(LoanStatus.BORROWED);
    when(loanService.renewLoan(5L, 3)).thenReturn(Map.of("loan", loan, "fine", 0, "history", List.of()));

    mockMvc.perform(post("/api/loans/5/renew")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraDays\":3}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fine").value(0));
  }

  @Test
  void returnLoan_defaultsToGoodWhenBodyOmittedAndRejectsNonStringCondition() throws Exception {
    Loan loan = new Loan();
    loan.setId(5L);
    loan.setStatus(LoanStatus.RETURNED);
    loan.setReturnCondition("GOOD");
    when(loanService.returnLoan(eq(5L), eq("GOOD"))).thenReturn(loan);

    mockMvc.perform(post("/api/loans/5/return"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.loan.returnCondition").value("GOOD"));

    mockMvc.perform(post("/api/loans/5/return")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"condition\":123}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void pickUpLoan_nonNumericPathIdReturns400JsonError() throws Exception {
    mockMvc.perform(post("/api/loans/abc/pickup"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }
}
