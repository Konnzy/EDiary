package com.ediary.backend.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.mail.Multipart;
import jakarta.mail.Session;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.mockito.ArgumentCaptor;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.http.HttpStatus;

class EmailServiceTest {
    private final JavaMailSender smtp = mock(JavaMailSender.class);
    private final GmailApiMailSender gmail = mock(GmailApiMailSender.class);
    private final EmailService service = new EmailService(smtp, gmail);

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "provider", "gmail-api");
        ReflectionTestUtils.setField(service, "fromAddress", "sender@example.com");
        ReflectionTestUtils.setField(service, "fromName", "Електронний щоденник");
        when(smtp.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void gmailModeNeverSendsUsingSmtp() throws Exception {
        String url = "https://ediary.example/parent/subjects?childId=1&tab=grades";
        assertTrue(service.sendWithAction("parent@example.com", "Оцінку змінено: з 9 на 8 із 12",
            "Предмет: Алгебра\nУчень: <script>Тест</script>", "Переглянути оцінку", url));
        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(gmail).send(sent.capture());
        verify(smtp, never()).send(any(MimeMessage.class));

        MimeMessage message = roundTrip(sent.getValue());
        Multipart related = (Multipart) message.getContent();
        assertTrue(message.isMimeType("multipart/related"));
        Multipart alternative = (Multipart) related.getBodyPart(0).getContent();
        assertTrue(related.getBodyPart(0).isMimeType("multipart/alternative"));
        assertTrue(alternative.getBodyPart(0).isMimeType("text/plain"));
        String plain = (String) alternative.getBodyPart(0).getContent();
        assertTrue(plain.contains("Оцінку змінено: з 9 на 8 із 12"));
        assertTrue(plain.contains(url));
        assertTrue(alternative.getBodyPart(1).isMimeType("text/html"));
        String html = (String) alternative.getBodyPart(1).getContent();
        assertTrue(html.contains("Попередня оцінка"));
        assertTrue(html.contains("Нова оцінка"));
        assertTrue(html.contains("href=\"" + url.replace("&", "&amp;") + "\""));
        assertTrue(html.contains("&lt;script&gt;Тест&lt;/script&gt;"));
        assertFalse(html.contains("<script>"));
        assertEquals("<ediary-logo>", related.getBodyPart(1).getHeader("Content-ID")[0]);
        assertTrue(related.getBodyPart(1).isMimeType("image/png"));
    }

    @Test
    void smtpModeStillWorks() throws Exception {
        ReflectionTestUtils.setField(service, "provider", "smtp");
        assertTrue(service.sendText("teacher@example.com", "Доступ", "Лист"));
        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(smtp).send(sent.capture());
        verifyNoInteractions(gmail);

        Multipart related = (Multipart) roundTrip(sent.getValue()).getContent();
        Multipart alternative = (Multipart) related.getBodyPart(0).getContent();
        assertEquals("Лист", alternative.getBodyPart(0).getContent());
        String html = (String) alternative.getBodyPart(1).getContent();
        assertTrue(html.contains("Електронний щоденник"));
        assertTrue(html.contains("Лист"));
        assertFalse(html.contains("<a href="));
    }

    private static MimeMessage roundTrip(MimeMessage message) throws Exception {
        message.saveChanges();
        var bytes = new ByteArrayOutputStream();
        message.writeTo(bytes);
        return new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(bytes.toByteArray()));
    }

    @Test
    void disabledDeliveryDoesNotContactProvider() {
        ReflectionTestUtils.setField(service, "enabled", false);
        assertFalse(service.sendText("teacher@example.com", "Доступ", "Лист"));
        verifyNoInteractions(gmail);
        verify(smtp, never()).createMimeMessage();
    }

    @Test
    void apiFailureIsReportedAsUnsent() throws Exception {
        doThrow(new RestClientException("test failure")).when(gmail).send(any(MimeMessage.class));
        assertFalse(service.sendText("teacher@example.com", "Доступ", "Лист"));
        verify(smtp, never()).send(any(MimeMessage.class));
    }

    @Test
    void invalidProviderDoesNotSendMail() {
        ReflectionTestUtils.setField(service,"provider","invalid");
        assertFalse(service.sendText("teacher@example.com","Доступ","Лист"));
        verifyNoInteractions(gmail);
        verify(smtp,never()).send(any(MimeMessage.class));
    }

    @Test
    void rejectedApiRequestDoesNotFallBackToSmtp() throws Exception {
        doThrow(new HttpClientErrorException(HttpStatus.FORBIDDEN)).when(gmail).send(any(MimeMessage.class));
        assertFalse(service.sendText("teacher@example.com","Доступ","Лист"));
        verify(smtp,never()).send(any(MimeMessage.class));
    }
}
