package com.finvault;

import static com.finvault.Ledger.check;

import jakarta.servlet.http.HttpSession;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/api", headers = "X-FinVault=1")
class Access {

  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final MailSender mail;

  @Value("${ADMIN_EMAIL:}")
  String admin;

  Access(JdbcTemplate db, BCryptPasswordEncoder encoder, MailSender mail) {
    this.db = db;
    this.encoder = encoder;
    this.mail = mail;
  }

  record Login(String email, String password, String name, String code) {}

  @PostMapping("/auth/{action}")
  Object auth(
    @PathVariable String action,
    @RequestBody Login data,
    HttpSession session,
    jakarta.servlet.http.HttpServletRequest request
  ) {
    if (action.equals("logout")) {
      session.invalidate();
      return Map.of();
    }
    String email = data.email().trim().toLowerCase(Locale.ROOT);
    check(
      email.matches("[a-z0-9._+-]+@[a-z0-9.-]+[.][a-z]{2,}") &&
        email.length() < 180,
      "Invalid email"
    );
    String password = data.password();
    if (Set.of("register", "reset", "verify").contains(action)) check(
      password != null &&
        password.length() >= 10 &&
        password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <=
          72 &&
        password.matches(".*[0-9].*") &&
        password.matches(".*[A-Za-z].*"),
      "Use 10–72 bytes including letters and numbers"
    );
    switch (action) {
      case "register", "forgot", "resend" -> {
        boolean reset = action.equals("forgot");
        if (action.equals("register")) {
          check(
            data.name() != null &&
              !data.name().isBlank() &&
              data.name().length() < 80,
            "Enter a name"
          );
          db.update(
            "insert into member(email,hash,name,role) values (?,?,?,?) on conflict do nothing",
            email,
            encoder.encode(password),
            data.name(),
            email.equalsIgnoreCase(admin) ? "SUPER_ADMIN" : "CUSTOMER"
          );
        }
        String token = UUID.randomUUID().toString();
        if (
          db.update(
            "update member set code=?,expires=now()+interval '15 minutes' where email=? and verified=?",
            encoder.encode(token),
            email,
            reset
          ) > 0
        ) {
          var m = new SimpleMailMessage();
          m.setFrom("service@finvault.test");
          m.setTo(email);
          m.setSubject(reset ? "Reset password" : "Verify email");
          m.setText(
            "FinVault simulation. Single-use code valid for 15 minutes:\n" +
              token
          );
          mail.send(m);
        }
      }
      case "verify", "reset" -> {
        boolean reset = action.equals("reset");
        var codes = db.queryForList(
          "select code from member where email=? and verified=? and expires>now()",
          String.class,
          email,
          reset
        );
        check(
          !codes.isEmpty() && encoder.matches(data.code(), codes.getFirst()),
          "Invalid or expired code"
        );
        check(
          db.update(
            "update member set verified=true,code=null,hash=coalesce(?,hash),revision=revision+1,locked_until=null,failures=0 where email=? and code=?",
            encoder.encode(password),
            email,
            codes.getFirst()
          ) == 1,
          "Code already used"
        );
      }
      case "login" -> {
        var rows = db.queryForList(
          "select hash,revision from member where email=? and verified and (locked_until is null or locked_until<now())",
          email
        );
        if (
          rows.isEmpty() ||
          !encoder.matches(password, (String) rows.getFirst().get("hash"))
        ) {
          db.update(
            "update member set failures=failures+1,locked_until=case when failures>=4 then now()+interval '10 minutes' end where email=? and (locked_until is null or locked_until<now())",
            email
          );
          audit(email, "Login denied");
          throw new IllegalArgumentException(
            "Login failed. Check verification or retry later."
          );
        }
        db.update("update member set failures=0 where email=?", email);
        session.setAttribute("email", email);
        session.setAttribute("revision", rows.getFirst().get("revision"));
        request.changeSessionId();
      }
      default -> throw new IllegalArgumentException("Unknown action");
    }
    audit(email, action);
    return Map.of("ok", true);
  }

  void audit(String email, String event) {
    db.update("insert into audit(actor,event) values(?,?)", email, event);
  }

  Map<String, Object> member(HttpSession session) {
    var rows = db.queryForList(
      "select email,name,role,phone,address,kyc,identity_note from member where email=? and revision=? and verified",
      session.getAttribute("email"),
      session.getAttribute("revision")
    );
    if (
      rows.isEmpty()
    ) throw new org.springframework.web.server.ResponseStatusException(
      HttpStatus.UNAUTHORIZED
    );
    return rows.getFirst();
  }
}

@RestControllerAdvice
class Errors {

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  Map<String, String> invalid(Exception e) {
    return Map.of("error", e.getMessage());
  }

  @ExceptionHandler({
    org.springframework.dao.DataAccessException.class,
    NullPointerException.class,
    MailException.class,
  })
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  Map<String, String> other(Exception e) {
    return Map.of(
      "error",
      e instanceof MailException
        ? "Mail unavailable. Retry sending the code."
        : "Check the request and try again."
    );
  }
}
