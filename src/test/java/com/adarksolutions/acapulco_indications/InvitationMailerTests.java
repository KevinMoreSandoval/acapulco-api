package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import java.util.Properties;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.server.ResponseStatusException;
import com.adarksolutions.acapulco_indications.service.InvitationMailer;

class InvitationMailerTests {
    @Test
    @SuppressWarnings("unchecked")
    void rendersWelcomeButtonEscapesNamesAndIncludesPlainTextAlternative() throws Exception {
        var sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        new InvitationMailer(provider, "sender@example.com").send("recipient@example.com", "Ana <script>", "https://example.com/crear-contrasena#token=test-token", 24);
        verify(sender).send(message);
        message.saveChanges();
        assertThat(message.getSubject()).isEqualTo("Crea tu contraseña | ADARK Solutions");
        assertThat(((jakarta.mail.internet.InternetAddress) message.getFrom()[0]).getPersonal()).isEqualTo("ADARK Solutions");
        var bytes = new java.io.ByteArrayOutputStream(); message.writeTo(bytes);
        String source = bytes.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(source).contains("text/plain", "text/html", "recipient@example.com");
        var mixed = (jakarta.mail.Multipart) message.getContent();
        var related = (jakarta.mail.Multipart) mixed.getBodyPart(0).getContent();
        var alternatives = (jakarta.mail.Multipart) related.getBodyPart(0).getContent();
        var logo = related.getBodyPart(1);
        assertThat(logo.getHeader("Content-ID")).contains("<adark-logo>");
        assertThat(logo.getDisposition()).isEqualTo("inline");
        assertThat(logo.isMimeType("image/png")).isTrue();
        try (var stream = logo.getInputStream()) {
            assertThat(stream.readAllBytes()).startsWith(new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47});
        }
        assertThat(alternatives.getBodyPart(1).getContent().toString())
                .contains("Crear mi contraseña", "Ana &lt;script&gt;", "https://example.com/crear-contrasena#token=test-token", "24 horas",
                        "cid:adark-logo", "ADARK Solutions", "#11ed85", "#212121")
                .doesNotContain("Ana <script>");
    }

    @Test
    @SuppressWarnings("unchecked")
    void emailFailureDoesNotExposeSmtpDetailsOrTheInvitationLink() {
        var sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        when(sender.createMimeMessage()).thenThrow(new MailSendException("private-token-and-server-details"));
        assertThatThrownBy(() -> new InvitationMailer(provider, "sender@example.com").send("recipient@example.com", "Ana", "secret-link", 24))
                .isInstanceOf(ResponseStatusException.class).hasMessageNotContaining("private-token").hasMessageNotContaining("secret-link")
                .hasNoCause();
    }
}
