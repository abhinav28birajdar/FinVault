package com.finvault;

import static com.finvault.Ledger.check;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class Jobs {

  final Ledger ledger;
  final JdbcTemplate db;
  final TransactionTemplate tx;

  Jobs(Ledger ledger, JdbcTemplate db, TransactionTemplate tx) {
    this.ledger = ledger;
    this.db = db;
    this.tx = tx;
  }

  @Scheduled(fixedDelay = 60000)
  void tick() {
    for (var id : db.queryForList(
      "select id from movement where status='UNDER_REVIEW' and created<now()-interval '24 hours'",
      UUID.class
    ))
      ledger.settle(id, false, "Expired");
    for (long id : db.queryForList(
      "select id from item where state='Active' and kind in ('Scheduled','Fixed') and due<=current_date",
      Long.class
    )) {
      try {
        tx.executeWithoutResult(s -> run(id));
      } catch (IllegalArgumentException ex) {
        db.update(
          "update item set state='Failed',note=? where id=? and state='Active' and kind='Scheduled'",
          ex.getMessage(),
          id
        );
      }
    }
  }

  void run(long id) {
    var rows = db.queryForList(
      "select * from item where id=? and state='Active' and due<=current_date for update skip locked",
      id
    );
    if (rows.isEmpty()) return;
    var r = rows.getFirst();
    String user = (String) r.get("owner"),
      a = (String) r.get("account");
    var amount = (BigDecimal) r.get("amount");
    if (r.get("kind").equals("Scheduled")) ledger.move(
      user,
      "scheduled:" + id + ":" + r.get("due"),
      a,
      (String) r.get("target"),
      amount,
      "Transfer",
      (String) r.get("label"),
      false
    );
    else {
      var interest = amount
        .multiply(new BigDecimal("0.005"))
        .multiply(BigDecimal.valueOf((int) r.get("months")))
        .setScale(2, RoundingMode.HALF_EVEN);
      ledger.move(
        user,
        "principal:" + id,
        "SYSTEM",
        a,
        amount,
        "Maturity",
        "Principal",
        true
      );
      ledger.move(
        user,
        "interest:" + id,
        "SYSTEM",
        a,
        interest,
        "Interest",
        "6% simple",
        true
      );
    }
    if (
      r.get("kind").equals("Scheduled") &&
      r.get("months") instanceof Integer n &&
      n > 1
    ) db.update(
      "update item set months=months-1,due=due+interval '1 month' where id=?",
      id
    );
    else db.update("update item set state='Processed' where id=?", id);
  }
}
