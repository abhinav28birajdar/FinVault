package com.finvault;

import static com.finvault.Ledger.check;

import jakarta.servlet.http.HttpSession;
import java.io.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/api", headers = "X-FinVault=1")
class Statements {

  final Access access;

  Statements(Access access) {
    this.access = access;
  }

  @GetMapping("/statement/{format}")
  byte[] statement(
    HttpSession session,
    @PathVariable String format,
    @RequestParam String account
  ) throws IOException {
    var user = access.member(session).get("email");
    check(
      !access.db
        .queryForList(
          "select id from account where owner=? and id=?",
          user,
          account
        )
        .isEmpty(),
      "Access denied"
    );
    var lines = access.db.queryForList(
      "select to_char(m.completed,'YYYY-MM-DD HH24:MI')||','||m.kind||','||p.delta||','||m.id from movement m join posting p on p.ref=m.id where p.account=? order by m.completed",
      String.class,
      account
    );
    lines.addFirst("Posted,Activity,INR,Reference");
    if (format.equals("csv")) return String.join("\r\n", lines).getBytes(
      StandardCharsets.UTF_8
    );
    try (var doc = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
      var font = new PDType1Font(Standard14Fonts.FontName.COURIER);
      for (int i = 0; i < lines.size(); i += 48) {
        var page = new PDPage();
        doc.addPage(page);
        try (var out = new PDPageContentStream(doc, page)) {
          out.beginText();
          out.setFont(font, 10);
          out.newLineAtOffset(36, 750);
          out.setLeading(14);
          out.showText("FinVault / " + account + " / Simulated statement");
          out.newLine();
          for (var line : lines.subList(i, Math.min(i + 48, lines.size()))) {
            out.newLine();
            out.showText(line.replace(",", "  "));
          }
          out.endText();
        }
      }
      doc.save(bytes);
      return bytes.toByteArray();
    }
  }
}
