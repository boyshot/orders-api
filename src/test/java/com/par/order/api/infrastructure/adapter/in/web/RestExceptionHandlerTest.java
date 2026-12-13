package com.par.order.api.infrastructure.adapter.in.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.par.order.api.domain.model.DomainRuleException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;

class RestExceptionHandlerTest {

  private final RestExceptionHandler handler = new RestExceptionHandler();

  @Test
  void handleDomainRule_returnsUnprocessableContent() {
    ProblemDetail problem = handler.handleDomainRule(new DomainRuleException("Invalid order"));

    assertEquals(HttpStatus.UNPROCESSABLE_CONTENT.value(), problem.getStatus());
    assertEquals("Business rule violation", problem.getTitle());
    assertEquals("Invalid order", problem.getDetail());
  }

  @Test
  void handleIllegalArgument_returnsBadRequest() {
    ProblemDetail problem =
        handler.handleIllegalArgument(new IllegalArgumentException("Invalid id"));

    assertEquals(HttpStatus.BAD_REQUEST.value(), problem.getStatus());
    assertEquals("Invalid parameter", problem.getTitle());
    assertEquals("Invalid id", problem.getDetail());
  }

  @Test
  void handleValidation_returnsBadRequest() {
    var bindingResult = new BeanPropertyBindingResult(new Object(), "request");
    var exception = new MethodArgumentNotValidException(null, bindingResult);

    ProblemDetail problem = handler.handleValidation(exception);

    assertEquals(HttpStatus.BAD_REQUEST.value(), problem.getStatus());
    assertEquals("Validation failed", problem.getTitle());
    assertEquals("One or more fields are invalid", problem.getDetail());
  }
}
