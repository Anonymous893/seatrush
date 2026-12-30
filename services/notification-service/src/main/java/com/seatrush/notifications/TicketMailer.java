package com.seatrush.notifications;

import com.seatrush.common.events.DomainEvent.BookingConfirmed;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Component
class TicketMailer {
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE, MMMM d 'at' h:mm a z", Locale.US).withZone(ZoneId.of("America/New_York"));

    private final JavaMailSender mail;
    private final String from;

    TicketMailer(JavaMailSender mail, @Value("${seatrush.mail.from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    void send(BookingConfirmed booking) {
        try {
            var message = mail.createMimeMessage();
            var helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(booking.userEmail());
            helper.setSubject("Your tickets for " + booking.eventTitle());
            helper.setText(html(booking), true);
            for (var ticket : booking.tickets()) {
                helper.addInline(ticket.code(), new ByteArrayResource(QrCodes.png(ticket.code())), "image/png");
            }
            mail.send(message);
        } catch (MessagingException e) {
            throw new IllegalStateException("Could not build ticket email for " + booking.reference(), e);
        }
    }

    private static String html(BookingConfirmed b) {
        var tickets = new StringBuilder();
        for (var t : b.tickets()) {
            tickets.append("""
                    <tr><td style="padding:16px;border-top:1px solid #e4e4e7">
                      <strong>%s</strong><br>Row %s, Seat %d<br>
                      <img src="cid:%s" width="160" height="160" alt="Ticket QR code">
                    </td></tr>""".formatted(esc(t.section()), esc(t.row()), t.seat(), t.code()));
        }
        return """
                <div style="font-family:system-ui,sans-serif;max-width:520px;margin:auto;color:#18181b">
                  <h1 style="font-size:22px">You're going, %s!</h1>
                  <p><strong>%s</strong><br>%s<br>%s</p>
                  <p>Booking %s, total $%.2f</p>
                  <table style="width:100%%;border-collapse:collapse">%s</table>
                </div>""".formatted(esc(b.userName()), esc(b.eventTitle()), esc(b.venueName()),
                WHEN.format(b.startsAt()), b.reference(), b.totalCents() / 100.0, tickets);
    }

    private static String esc(String text) {
        return HtmlUtils.htmlEscape(text == null ? "" : text);
    }
}
