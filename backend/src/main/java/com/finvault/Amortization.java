package com.finvault;

import static com.finvault.Ledger.check;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

public record Amortization(
  int month,
  BigDecimal payment,
  BigDecimal interest,
  BigDecimal remaining
) {
  public static List<Amortization> schedule(
    BigDecimal balance,
    BigDecimal annualPercent,
    int months
  ) {
    check(
      months > 0 &&
        months <= 360 &&
        annualPercent.signum() >= 0 &&
        balance.signum() > 0,
      "Invalid terms"
    );
    var rate = annualPercent.divide(
      BigDecimal.valueOf(1200),
      16,
      RoundingMode.HALF_EVEN
    );
    var factor = BigDecimal.ONE.add(rate).pow(months, MathContext.DECIMAL128);
    var emi =
      rate.signum() == 0
        ? balance.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_EVEN)
        : balance
            .multiply(rate)
            .multiply(factor)
            .divide(factor.subtract(BigDecimal.ONE), 2, RoundingMode.HALF_EVEN);
    var rows = new ArrayList<Amortization>();
    for (int i = 1; i <= months && balance.signum() > 0; i++) {
      var interest = balance.multiply(rate).setScale(2, RoundingMode.HALF_EVEN);
      var principal =
        i == months ? balance : emi.subtract(interest).min(balance);
      balance = balance.subtract(principal);
      rows.add(new Amortization(i, principal.add(interest), interest, balance));
    }
    return rows;
  }
}
