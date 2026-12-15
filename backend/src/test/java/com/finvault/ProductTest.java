package com.finvault;

import static com.finvault.Ledger.check;
import static org.assertj.core.api.Assertions.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class ProductTest {

  @Autowired
  Jobs jobs;

  @Autowired
  JdbcTemplate db;

  @Test
  void amortization() {
    var zero = Amortization.schedule(
      BigDecimal.valueOf(100),
      BigDecimal.ZERO,
      3
    );
    assertThat(zero.getLast().payment()).isEqualByComparingTo("33.34");
    var rows = Amortization.schedule(
      BigDecimal.valueOf(10000),
      BigDecimal.valueOf(12),
      12
    );
    assertThat(rows.getFirst().payment()).isEqualByComparingTo("888.49");
    assertThat(rows.getLast().remaining()).isEqualByComparingTo("0");
  }

  @Test
  @Transactional
  void maturity() {
    String u = UUID.randomUUID().toString();
    db.update(
      "insert into member(email,name,hash) values(?,'Test','disabled')",
      u
    );
    db.update("insert into account(id,owner) values(?,?)", u, u);
    long id = db.queryForObject(
      "insert into item(owner,kind,account,amount,months,due,state) values(?,'Fixed',?,1000,12,current_date,'Active') returning id",
      Long.class,
      u,
      u
    );
    jobs.run(id);
    jobs.run(id);
    assertThat(
      db.queryForObject(
        "select balance from account where id=?",
        BigDecimal.class,
        u
      )
    ).isEqualByComparingTo("1060");
  }

  @Test
  void precision() {
    assertThatThrownBy(() ->
      Ledger.money(new BigDecimal("1.001"))
    ).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Ledger.money(BigDecimal.ZERO)).isInstanceOf(
      IllegalArgumentException.class
    );
  }
}
