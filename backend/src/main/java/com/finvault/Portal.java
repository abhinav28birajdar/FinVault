package com.finvault;

import static com.finvault.Ledger.check;

import jakarta.servlet.http.HttpSession;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/api", headers = "X-FinVault=1")
class Portal {

  final Access access;
  final JdbcTemplate db;
  final Ledger ledger;

  Portal(Access access, JdbcTemplate db, Ledger ledger) {
    this.access = access;
    this.db = db;
    this.ledger = ledger;
  }

  static boolean admin(String role) {
    return Set.of("ADMIN", "SUPER_ADMIN").contains(role);
  }

  @GetMapping("/home")
  Map<String, Object> home(HttpSession session) {
    var me = access.member(session);
    String user = (String) me.get("email"),
      role = (String) me.get("role");
    boolean staff = admin(role) || role.equals("BANK_EMPLOYEE"),
      risk = admin(role) || role.equals("FRAUD_ANALYST");
    var data = new HashMap<String, Object>();
    data.put("me", me);
    data.put(
      "accounts",
      db.queryForList("select * from account where owner=? order by id", user)
    );
    data.put(
      "history",
      db.queryForList(
        "select id,src,dst,amount,kind,memo,status,created,risk from movement where src in(select id from account where owner=?) or dst in(select id from account where owner=?) order by created desc",
        user,
        user
      )
    );
    data.put(
      "items",
      db.queryForList("select * from item where owner=? order by id desc", user)
    );
    data.put(
      "alerts",
      db.queryForList(
        "select * from notice where owner=? order by id desc limit 100",
        user
      )
    );
    if (staff) {
      data.put(
        "members",
        db.queryForList(
          "select email,name,kyc,identity_note,role from member where verified order by email"
        )
      );
      data.put(
        "queue",
        db.queryForList(
          "select * from item where kind in ('Loan','Support') and state='Pending'"
        )
      );
    }
    if (risk) data.put(
      "holds",
      db.queryForList("select * from movement where status='UNDER_REVIEW'")
    );
    if (admin(role)) {
      data.put(
        "audit",
        db.queryForList("select * from audit order by id desc limit 100")
      );
      data.put(
        "bank",
        db.queryForList(
          "select a.*,r.ledger from account a join reconciliation r using(id) order by owner"
        )
      );
      data.put(
        "journal",
        db.queryForList(
          "select * from movement order by created desc limit 200"
        )
      );
    }
    return data;
  }

  record Command(
    String account,
    String target,
    String label,
    BigDecimal amount,
    String key,
    Integer months,
    LocalDate due,
    String id,
    String note
  ) {}

  @PostMapping("/{action}")
  @Transactional
  Object act(
    @PathVariable String action,
    @RequestBody Command c,
    HttpSession session
  ) {
    var me = access.member(session);
    String user = (String) me.get("email"),
      role = (String) me.get("role");
    String a = c.account,
      t = c.target,
      l = c.label;
    if (Set.of("Fixed", "Repay", "Payoff").contains(action)) {
      UUID.fromString(c.key);
      String payload = action + c.toString();
      if (
        db.update(
          "insert into command_key values(?,?,?) on conflict do nothing",
          user,
          c.key,
          payload
        ) == 0
      ) {
        check(
          payload.equals(
            db.queryForObject(
              "select payload from command_key where actor=? and token=?",
              String.class,
              user,
              c.key
            )
          ),
          "Key reused"
        );
        return Map.of("ok", true);
      }
    }
    access.audit(user, action + " " + Objects.toString(c.id, ""));
    switch (action) {
      case "Profile" -> db.update(
        "update member set name=?,phone=?,address=? where email=?",
        l,
        t,
        c.note,
        user
      );
      case "Verification" -> db.update(
        "update member set kyc='PENDING',identity_note=? where email=?",
        l,
        user
      );
      case "Read" -> db.update(
        "update notice set seen=true where owner=?",
        user
      );
      case "Open" -> {
        check(
          Set.of("Savings", "Current", "Student").contains(t),
          "Invalid type"
        );
        db.update(
          "insert into account(id,owner,kind,nickname) values(?,?,?,?)",
          "FV" +
            UUID.randomUUID()
              .toString()
              .substring(0, 12)
              .replace("-", "")
              .toUpperCase(),
          user,
          t,
          l
        );
      }
      case "Freeze", "Activate", "Close" -> {
        String state = action.equals("Freeze")
          ? admin(role)
            ? "SUSPENDED"
            : "FROZEN"
          : action.equals("Activate")
            ? "ACTIVE"
            : "CLOSED";
        check(
          db.update(
            "update account set status=? where id=? and owner is not null and (owner=? or ?) and status<>'CLOSED' and (status<>'SUSPENDED' or ?) and (?<>'CLOSED' or (balance=0 and held=0 and not exists(select 1 from movement where (src=? or dst=?) and status='UNDER_REVIEW') and not exists(select 1 from item where account=? and state in ('Active','Pending','Frozen'))))",
            state,
            a,
            user,
            admin(role),
            admin(role),
            state,
            a,
            a,
            a
          ) == 1,
          "Check ownership, balance and open products"
        );
      }
      case "Deposit", "Withdraw", "Transfer", "Bill", "External" -> {
        boolean deposit = action.equals("Deposit"),
          transfer = action.equals("Transfer");
        check(
          !"SYSTEM".equals(a) && (!transfer || !"SYSTEM".equals(t)),
          "Invalid account"
        );
        return ledger.move(
          user,
          "manual:" + UUID.fromString(c.key),
          deposit ? "SYSTEM" : a,
          deposit ? a : transfer ? t : "SYSTEM",
          c.amount,
          action,
          l,
          false
        );
      }
      case "Reverse" -> {
        check(admin(role), "Access denied");
        var original = db.queryForMap(
          "select * from movement where id=? for update",
          UUID.fromString(c.id)
        );
        check(
          "COMPLETED".equals(original.get("status")) &&
            Set.of(
              "Deposit",
              "Withdraw",
              "Transfer",
              "Bill",
              "External"
            ).contains(original.get("kind")),
          "Cannot reverse"
        );
        ledger.move(
          user,
          "reverse:" + c.id,
          (String) original.get("dst"),
          (String) original.get("src"),
          (BigDecimal) original.get("amount"),
          "Reversal",
          c.id,
          true
        );
        db.update(
          "update movement set status='REVERSED' where id=?",
          UUID.fromString(c.id)
        );
      }
      case "Approve", "Reject" -> {
        check(admin(role) || role.equals("FRAUD_ANALYST"), "Access denied");
        ledger.settle(UUID.fromString(c.id), action.equals("Approve"), c.note);
        access.audit(user, "Review " + c.note);
      }
      case "Verify", "Decline" -> {
        check(admin(role) || role.equals("BANK_EMPLOYEE"), "Access denied");
        db.update(
          "update member set kyc=? where email=? and kyc='PENDING'",
          action.equals("Verify") ? "VERIFIED" : "REJECTED",
          t
        );
        ledger.notifyUser(t, action + " • " + c.note);
      }
      case "Role" -> {
        check(
          role.equals("SUPER_ADMIN") &&
            !user.equals(t) &&
            Set.of(
              "CUSTOMER",
              "ADMIN",
              "BANK_EMPLOYEE",
              "FRAUD_ANALYST"
            ).contains(l),
          "Access denied"
        );
        db.update(
          "update member set role=?,revision=revision+1 where email=?",
          l,
          t
        );
      }
      default -> products(action, c, user, role);
    }
    return Map.of("ok", true);
  }

  @GetMapping("/schedule")
  List<Amortization> schedule(
    HttpSession session,
    @RequestParam BigDecimal amount,
    @RequestParam int months
  ) {
    access.member(session);
    return Amortization.schedule(
      Ledger.money(amount),
      BigDecimal.valueOf(12),
      months
    );
  }

  void products(String action, Command c, String user, String role) {
    String a = c.account,
      l = c.label,
      t = c.target;
    if (
      Set.of(
        "Card",
        "Beneficiary",
        "Loan",
        "Fixed",
        "Scheduled",
        "Support",
        "Goal",
        "Budget"
      ).contains(action)
    ) {
      if (Set.of("Loan", "Card", "Fixed", "Scheduled").contains(action)) {
        check(
          db
            .queryForList(
              "select id from account where id=? and owner=? and status='ACTIVE' for update",
              a,
              user
            )
            .size() == 1,
          "Choose an active account"
        );
      } else a = null;
      if (action.equals("Beneficiary") || action.equals("Scheduled")) check(
        !"SYSTEM".equals(t) &&
          db
            .queryForList(
              "select id from account where id=? and status='ACTIVE'",
              t
            )
            .size() == 1,
        "Invalid destination"
      );
      if (!Set.of("Support", "Beneficiary").contains(action)) Ledger.money(
        c.amount
      );
      if (action.equals("Scheduled") && c.months != null) check(
        c.months >= 1 && c.months <= 120,
        "Choose 1–120 transfers"
      );
      if (action.equals("Scheduled")) check(
        c.due != null && !c.due.isBefore(LocalDate.now()),
        "Select a future date"
      );
      if (action.equals("Loan")) check(
        c.amount.compareTo(BigDecimal.valueOf(99000)) <= 0,
        "Maximum loan ₹99,000"
      );
      if (action.equals("Loan") || action.equals("Fixed")) check(
        c.months >= 1 &&
          c.months <= 120 &&
          c.amount.compareTo(BigDecimal.valueOf(100)) >= 0,
        "Minimum ₹100, 1–120 months"
      );
      boolean fixed = action.equals("Fixed");
      if (fixed) {
        check(
          c.amount.compareTo(BigDecimal.valueOf(90000)) <= 0,
          "Maximum ₹90,000"
        );
        ledger.move(
          user,
          "fixed:" + c.key,
          a,
          "SYSTEM",
          c.amount,
          "Fixed",
          l,
          true
        );
      }
      String state = Set.of("Loan", "Support").contains(action)
        ? "Pending"
        : "Active";
      db.update(
        "insert into item(owner,kind,label,account,target,amount,months,due,state,note) values(?,?,?,?,?,?,?,?,?,?)",
        user,
        action,
        l,
        a,
        t,
        c.amount,
        c.months,
        fixed
          ? LocalDate.now().plusMonths(c.months)
          : action.equals("Card")
            ? LocalDate.now().plusYears(3)
            : c.due,
        state,
        c.note
      );
      ledger.notifyUser(user, action + " • " + state);
      return;
    }
    long id = Long.parseLong(c.id);
    var row = db.queryForMap("select * from item where id=? for update", id);
    String owner = (String) row.get("owner"),
      kind = (String) row.get("kind"),
      state = (String) row.get("state"),
      account = (String) row.get("account");
    BigDecimal amount = (BigDecimal) row.get("amount");
    if (action.equals("Accept") || action.equals("Deny")) {
      check(
        (admin(role) || role.equals("BANK_EMPLOYEE")) &&
          state.equals("Pending") &&
          !user.equals(owner),
        "Review denied"
      );
      state = action.equals("Accept") ? "Active" : "Rejected";
      if (kind.equals("Support")) state = "Resolved";
      else if (state.equals("Active")) {
        ledger.move(
          owner,
          "loan:" + id,
          "SYSTEM",
          account,
          amount,
          "Loan",
          "Disbursement",
          true
        );
        db.update(
          "update item set due=current_date+interval '1 month' where id=?",
          id
        );
      }
    } else {
      check(
        owner.equals(user) && Set.of("Active", "Frozen").contains(state),
        "Unavailable"
      );
      switch (action) {
        case "Remove" -> {
          check(
            Set.of(
              "Beneficiary",
              "Goal",
              "Budget",
              "Scheduled",
              "Card"
            ).contains(kind),
            "Cannot remove"
          );
          state = "Closed";
        }
        case "Toggle" -> {
          check(kind.equals("Card"), "Select card");
          state = state.equals("Frozen") ? "Active" : "Frozen";
        }
        case "Repay", "Payoff" -> {
          check(kind.equals("Loan"), "Select loan");
          int months = (int) row.get("months");
          var emi = Amortization.schedule(
            amount,
            BigDecimal.valueOf(12),
            months
          ).getFirst();
          boolean full = action.equals("Payoff");
          ledger.move(
            user,
            "repay:" + c.key,
            account,
            "SYSTEM",
            full ? amount.add(emi.interest()) : emi.payment(),
            "Repayment",
            "Loan " + id,
            true
          );
          var remaining = full ? BigDecimal.ZERO : emi.remaining();
          if (remaining.signum() == 0) state = "Closed";
          db.update(
            "update item set months=months-1,amount=?,due=due+interval '1 month' where id=?",
            remaining,
            id
          );
        }
        default -> throw new IllegalArgumentException("Invalid action");
      }
    }
    db.update(
      "update item set state=?,note=coalesce(?,note) where id=?",
      state,
      c.note,
      id
    );
    ledger.notifyUser(
      owner,
      kind + " • " + state + " " + Objects.toString(c.note, "")
    );
  }
}
