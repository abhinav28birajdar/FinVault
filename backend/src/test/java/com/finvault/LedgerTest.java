package com.finvault;

import static com.finvault.Ledger.check;
import static org.assertj.core.api.Assertions.*;

import java.math.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class LedgerTest {

  @Autowired
  Ledger ledger;

  @Autowired
  JdbcTemplate db;

  String user = UUID.randomUUID().toString(),
    a = "A" + user,
    b = "B" + user;

  @BeforeEach
  void setup() {
    db.update(
      "insert into member(email,hash,name) values(?,'disabled','Test')",
      user
    );
    db.update(
      "insert into account(id,owner) values(?,?),(?,?)",
      a,
      user,
      b,
      user
    );
    ledger.move(
      user,
      "fund",
      "SYSTEM",
      a,
      new BigDecimal("1000"),
      "Deposit",
      "",
      false
    );
  }

  Map<String, Object> pay(String key, int n) {
    return ledger.move(
      user,
      key,
      a,
      b,
      BigDecimal.valueOf(n),
      "Transfer",
      "",
      false
    );
  }

  @Test
  void race() throws Exception {
    var gate = new CyclicBarrier(2);
    Callable<Integer> attempt = () -> {
      gate.await();
      try {
        pay(UUID.randomUUID().toString(), 800);
        return 1;
      } catch (IllegalArgumentException ex) {
        assertThat(ex).hasMessageContaining("Insufficient");
        return 0;
      }
    };
    try (var pool = Executors.newFixedThreadPool(2)) {
      var x = pool.submit(attempt);
      var y = pool.submit(attempt);
      assertThat(x.get() + y.get()).isOne();
    }
    assertThat(
      db.queryForObject(
        "select balance from account where id=?",
        BigDecimal.class,
        a
      )
    ).isEqualByComparingTo("200");
    assertThat(
      db.queryForList(
        "select ref from posting group by ref having sum(delta)<>0 or count(*)<>2"
      )
    ).isEmpty();
    assertThat(
      db.queryForList("select * from reconciliation where ledger<>balance")
    ).isEmpty();
  }

  @Test
  void replay() {
    assertThat(pay("one", 100)).isEqualTo(pay("one", 100));
    assertThatThrownBy(() -> pay("one", 101)).hasMessageContaining("key");
  }

  @Test
  void unauthorized() {
    assertThatThrownBy(() ->
      ledger.move("other", "x", a, b, BigDecimal.ONE, "Transfer", "", false)
    ).hasMessageContaining("denied");
  }

  @Test
  void hold() {
    ledger.move(
      user,
      "more",
      "SYSTEM",
      a,
      new BigDecimal("50000"),
      "Deposit",
      "",
      false
    );
    var r = pay("risk", 50000);
    assertThat(r.get("status")).isEqualTo("UNDER_REVIEW");
    assertThatThrownBy(() -> pay("again", 2000)).hasMessageContaining(
      "Insufficient"
    );
    ledger.settle((UUID) r.get("id"), false, "Rejected");
    pay("retry", 2000);
  }
}
