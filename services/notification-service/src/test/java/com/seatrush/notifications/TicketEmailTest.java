package com.seatrush.notifications;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.seatrush.common.events.DomainEvent.BookingConfirmed;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TicketEmailTest {

    @Test
    void qrCodeScansBackToTheTicketCode() throws Exception {
        String code = "0123456789abcdef0123456789abcdef";
        var image = ImageIO.read(new ByteArrayInputStream(QrCodes.png(code)));
        var result = new QRCodeReader().decode(
                new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image))));
        assertThat(result.getText()).isEqualTo(code);
    }

    @Test
    void emailCarriesOneCodePerSeatAndEscapesNames() throws Exception {
        JavaMailSender sender = mock();
        when(sender.createMimeMessage()).thenReturn(new JavaMailSenderImpl().createMimeMessage());

        new TicketMailer(sender, "tickets@seatrush.test").send(new BookingConfirmed(UUID.randomUUID(), "REF12345",
                UUID.randomUUID(), "Rock & <Roll>", "Hall", Instant.now(), "u", "ana@example.test",
                "Ana <script>", 9000, "USD", List.of(new BookingConfirmed.Ticket("code-one", "Floor", "A", 1),
                new BookingConfirmed.Ticket("code-two", "Floor", "A", 2))));

        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        var raw = new ByteArrayOutputStream();
        sent.getValue().writeTo(raw);
        assertThat(sent.getValue().getAllRecipients()[0]).hasToString("ana@example.test");
        assertThat(raw.toString()).contains("<code-one>", "<code-two>").doesNotContain("<script>");
    }
}
