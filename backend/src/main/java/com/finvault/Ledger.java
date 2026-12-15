package com.finvault;

import static com.finvault.Ledger.check;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Ledger {

  final JdbcTemplate db;

  Ledger(JdbcTemplate db) {
    this.db = db;
  }

  static void check(boolean ok, String reason) {
    if (!ok) throw new IllegalArgumentException(reason);
  }

  static BigDecimal money(BigDecimal a) {
    check(
      a != null &&
        a.signum() > 0 &&
        a.scale() <= 2 &&
        a.compareTo(new BigDecimal("100000")) <= 0,
      "Enter ₹0.01 to ₹100,000 with at most two decimals"
    );
    return a;
  }

  void notifyUser(String owner, String body) {
    if (owner != null) db.update(
      "insert into notice(owner,body) values (?,?)",
      owner,
      body
    );
  }

  @Transactional
  public Map<String, Object> move(
    String actor,
    String key,
    String src,
    String dst,
    BigDecimal amount,
    String kind,
    String memo,
    boolean internal
  ) {
    money(amount);
    check(
      key != null && !key.isBlank() && key.length() <= 100 && !src.equals(dst),
      "Choose different accounts and a request key"
    );
    var accounts = db.queryForList(
      "select * from account where id in (?,?) order by id for update",
      src,
      dst
    );
    check(accounts.size() == 2, "Unknown account");
    var from = accounts.get(accounts.getFirst().get("id").equals(src) ? 0 : 1);
    var to = accounts.get(from == accounts.getFirst() ? 1 : 0);
    check(
      internal || actor.equals((src.equals("SYSTEM") ? to : from).get("owner")),
      "Access denied"
    );
    var old = db.queryForList(
      "select * from movement where actor=? and request=?",
      actor,
      key
    );
    if (!old.isEmpty()) {
      var row = old.getFirst();
      check(
        src.equals(row.get("src")) &&
          dst.equals(row.get("dst")) &&
          amount.compareTo((BigDecimal) row.get("amount")) == 0 &&
          kind.equals(row.get("kind")) &&
          Objects.equals(memo, row.get("memo")),
        "Request key already used"
      );
      return row;
    }
    for (var a : accounts)
      check("ACTIVE".equals(a.get("status")), "Account inactive");
    String risk = "";
    if (!src.equals("SYSTEM")) {
      check(
        ((BigDecimal) from.get("balance"))
          .subtract((BigDecimal) from.get("held"))
          .compareTo(amount) >= 0,
        "Insufficient available funds"
      );
      var totals = db.queryForMap(
        "select coalesce(sum(amount),0) spent,count(*) filter(where created>now()-interval '1 minute') velocity from movement where src=? and created>=current_date and status in ('COMPLETED','UNDER_REVIEW')",
        src
      );
      check(
        ((BigDecimal) totals.get("spent"))
          .add(amount)
          .compareTo(new BigDecimal("200000")) <= 0,
        "Daily limit reached"
      );
      if (!internal) {
        if (amount.compareTo(new BigDecimal("50000")) >= 0) risk =
          "80 • Large payment";
        else if ((long) totals.get("velocity") >= 5) risk =
          "65 • Rapid activity";
      }
    }
    UUID id = UUID.randomUUID();
    db.update(
      "insert into movement(id,actor,request,src,dst,amount,kind,memo,status,risk) values (?,?,?,?,?,?,?,?,'UNDER_REVIEW',?)",
      id,
      actor,
      key,
      src,
      dst,
      amount,
      kind,
      memo,
      risk
    );
    if (!src.equals("SYSTEM")) db.update(
      "update account set held=held+? where id=?",
      amount,
      src
    );
    if (risk.isEmpty()) settle(id, true, "Automatic");
    else notifyUser(actor, "Payment held • " + risk);
    return db.queryForMap("select * from movement where id=?", id);
  }

  @Transactional
  public void settle(UUID id, boolean approve, String reason) {
    var row = db.queryForMap(
      "select * from movement where id=? for update",
      id
    );
    check("UNDER_REVIEW".equals(row.get("status")), "Already resolved");
    var src = row.get("src");
    var dst = row.get("dst");
    var amount = (BigDecimal) row.get("amount");
    var accounts = db.queryForList(
      "select * from account where id in (?,?) order by id for update",
      src,
      dst
    );
    db.update(
      "update account set held=held-? where id=? and owner is not null",
      amount,
      src
    );
    if (approve) {
      for (var a : accounts) {
        check("ACTIVE".equals(a.get("status")), "Account inactive");
        var delta = src.equals(a.get("id")) ? amount.negate() : amount;
        db.update("insert into posting values(?,?,?)", id, a.get("id"), delta);
        db.update(
          "update account set balance=balance+? where id=?",
          delta,
          a.get("id")
        );
        notifyUser(
          (String) a.get("owner"),
          row.get("kind") + " • INR " + delta
        );
      }
    } else notifyUser((String) row.get("actor"), "Hold cancelled • " + reason);
    db.update(
      "update movement set status=?,completed=now() where id=?",
      approve ? "COMPLETED" : "CANCELLED",
      id
    );
  }
}
