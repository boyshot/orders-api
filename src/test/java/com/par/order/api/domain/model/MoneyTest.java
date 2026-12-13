package com.par.order.api.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

  @Test
  void createMoney_roundsToTwoDecimalsUsingHalfUp() {
    assertEquals(new BigDecimal("10.13"), new Money(new BigDecimal("10.125")).value());
  }

  @Test
  void createMoney_withNullOrNegativeValue_throws() {
    assertThrows(NullPointerException.class, () -> new Money(null));
    assertThrows(IllegalArgumentException.class, () -> new Money(new BigDecimal("-0.01")));
  }

  @Test
  void zero_returnsZeroWithTwoDecimalPlaces() {
    assertEquals(new BigDecimal("0.00"), Money.zero().value());
  }

  @Test
  void sum_addsValuesAndRejectsNull() {
    Money amount = new Money(new BigDecimal("10.25"));

    assertEquals(new BigDecimal("12.75"), amount.sum(new Money(new BigDecimal("2.50"))).value());
    assertThrows(NullPointerException.class, () -> amount.sum(null));
  }

  @Test
  void multiply_multipliesByPositiveQuantityAndRejectsNonPositiveQuantity() {
    Money amount = new Money(new BigDecimal("3.25"));

    assertEquals(new BigDecimal("9.75"), amount.multiply(3).value());
    assertThrows(IllegalArgumentException.class, () -> amount.multiply(0));
    assertThrows(IllegalArgumentException.class, () -> amount.multiply(-1));
  }
}
