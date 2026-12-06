package com.ediary.backend.notification.service;

import java.net.URI;
import org.springframework.web.util.HtmlUtils;

final class EmailTemplate {
    static final String LOGO_ID = "ediary-logo";

    private static final String LAYOUT = """
        <!doctype html>
        <html lang="uk">
        <head>
          <meta charset="UTF-8">
          <meta name="viewport" content="width=device-width, initial-scale=1">
          <title>%1$s</title>
        </head>
        <body style="margin:0;padding:0;background:#f6f8fb;color:#0f172a;font-family:Arial,Helvetica,sans-serif;">
          <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" bgcolor="#f6f8fb">
            <tr><td align="center" style="padding:32px 12px;">
              <!--[if mso]><table role="presentation" width="580" align="center"><tr><td><![endif]-->
              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:580px;">
                <tr><td bgcolor="#ffffff" style="border:1px solid #dbe4ef;border-radius:12px 12px 0 0;padding:14px 24px;">
                  <table role="presentation" cellspacing="0" cellpadding="0">
                    <tr>
                      <td width="29" valign="middle"><img src="cid:ediary-logo" alt="" width="29" height="29" style="display:block;border:0;"></td>
                      <td style="padding-left:10px;color:#0f172a;font-size:15px;font-weight:bold;line-height:20px;">Електронний щоденник</td>
                    </tr>
                  </table>
                </td></tr>
                <tr><td bgcolor="#ffffff" style="border:1px solid #dbe4ef;border-top:0;border-radius:0 0 12px 12px;padding:24px;">
                  <h1 style="margin:0 0 16px;color:#0f172a;font-size:26px;line-height:32px;">%1$s</h1>
                  %2$s
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="table-layout:fixed;font-size:14px;line-height:21px;">
                    %3$s
                  </table>
                  %4$s
                </td></tr>
                <tr><td align="center" style="padding:18px 12px 0;color:#536783;font-size:12px;line-height:19px;">
                  Автоматичне сповіщення від електронного щоденника.
                </td></tr>
              </table>
              <!--[if mso]></td></tr></table><![endif]-->
            </td></tr>
          </table>
        </body>
        </html>
        """;

    private EmailTemplate() {}

    static String render(String subject, String body, String actionLabel, String actionUrl) {
        var grade = NotificationText.GRADE_NOTICE.matcher(subject);
        boolean hasGrade = grade.matches();
        String heading = hasGrade ? grade.group(1) : subject;
        String score = hasGrade ? scoreCard(heading, grade.group(2), grade.group(3)) : "";
        StringBuilder rows = new StringBuilder();
        for (String line : body.lines().toList()) {
            if (!line.isBlank()) {
                rows.append(detailRow(line));
            }
        }
        return LAYOUT.formatted(escape(heading), score, rows, button(actionLabel, actionUrl));
    }

    private static String detailRow(String line) {
        int separator = line.indexOf(": ");
        if (separator > 0 && separator <= 45 && separator + 2 < line.length()) {
            return """
                <tr>
                  <td width="40%%" valign="top" style="padding:9px 8px 9px 0;border-bottom:1px solid #e5ebf3;color:#4c607b;overflow-wrap:anywhere;">%s</td>
                  <td valign="top" style="padding:9px 0;border-bottom:1px solid #e5ebf3;color:#18263b;font-weight:bold;overflow-wrap:anywhere;white-space:pre-wrap;">%s</td>
                </tr>
                """.formatted(escape(line.substring(0, separator)), escape(line.substring(separator + 2)));
        }
        return """
            <tr><td colspan="2" style="padding:6px 0;color:#334155;overflow-wrap:anywhere;white-space:pre-wrap;">%s</td></tr>
            """.formatted(escape(line));
    }

    private static String scoreCard(String heading, String previous, String current) {
        String label = "Оцінку видалено".equals(heading) ? "Видалена оцінка" : "Нова оцінка";
        String comparison = "";
        if (previous != null) {
            comparison = scoreCell("Попередня оцінка", previous)
                + "<td align=\"center\" valign=\"middle\" style=\"color:#536783;font-size:22px;\">&rarr;</td>";
        }
        return """
            <table role="presentation" width="100%%" cellspacing="0" cellpadding="0"
                   bgcolor="#f1f5f9" style="border:1px solid #e2e8f0;border-radius:8px;margin-bottom:14px;">
              <tr>%s%s</tr>
            </table>
            """.formatted(comparison, scoreCell(label, current
                + " <span style=\"color:#475569;font-size:13px;font-weight:normal;white-space:nowrap;\">із 12</span>"));
    }

    private static String scoreCell(String label, String value) {
        return """
            <td valign="top" style="padding:14px;">
              <div style="color:#466084;font-size:12px;line-height:18px;">%s</div>
              <div style="color:#0f172a;font-size:30px;font-weight:bold;line-height:35px;">%s</div>
            </td>
            """.formatted(label, value);
    }

    private static String button(String label, String url) {
        if (label == null || !isWebUrl(url)) {
            return "";
        }
        return """
            <table role="presentation" cellspacing="0" cellpadding="0" style="margin-top:19px;">
              <tr><td align="center" bgcolor="#1e293b" style="border-radius:8px;mso-padding-alt:13px 19px;">
                <a href="%s" style="display:inline-block;padding:13px 19px;color:#ffffff;font-size:14px;font-weight:bold;line-height:20px;text-decoration:none;mso-padding-alt:0;">%s</a>
              </td></tr>
            </table>
            """.formatted(escape(url), escape(label));
    }

    private static boolean isWebUrl(String url) {
        if (url == null) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            return uri.getHost() != null && uri.getUserInfo() == null
                && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
