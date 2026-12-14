package com.adarksolutions.acapulco_indications.service;

import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvitationMailer {
    private final ObjectProvider<JavaMailSender> senders;
    private final String from;

    public InvitationMailer(ObjectProvider<JavaMailSender> senders, @Value("${app.invitation.from:}") String from) {
        this.senders = senders;
        this.from = from;
    }

    public void send(String email, String firstName, String link, long expiryHours) {
        var sender = senders.getIfAvailable();
        if (sender == null || from.isBlank()) throw unavailable();
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from, "ADARK Solutions");
            helper.setTo(email);
            helper.setSubject("Crea tu contraseña | ADARK Solutions");
            String name = HtmlUtils.htmlEscape(firstName);
            String url = HtmlUtils.htmlEscape(link);
            helper.setText("Hola " + firstName + ". ADARK Solutions te da la bienvenida al sistema del Centro de Salud Acapulco. "
                    + "Crea tu contraseña en " + link + ". El enlace vence en " + expiryHours + " horas y se usa una sola vez.",
                """
                <!doctype html><html lang="es"><head><meta name="viewport" content="width=device-width, initial-scale=1"></head>
                <body style="margin:0;padding:0;background:#ffffff;font-family:Arial,Helvetica,sans-serif;color:#212121">
                <div style="display:none;max-height:0;overflow:hidden;mso-hide:all">Te damos la bienvenida. Establece tu contraseña para acceder al sistema.</div>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" bgcolor="#ffffff"><tr><td align="center" style="padding:40px 24px">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:520px;background:#ffffff">
                <tr><td align="left" style="padding:0 0 32px;border-bottom:1px solid #e9e9e9">
                <img src="cid:adark-logo" alt="ADARK Solutions" width="160" style="display:block;width:160px;max-width:100%%;height:auto;border:0;color:#212121;font-size:16px">
                </td></tr>
                <tr><td style="padding:36px 0 32px">
                <p style="margin:0 0 12px;color:#737373;font-size:12px;line-height:1.5">Centro de Salud Acapulco</p>
                <h1 style="margin:0 0 28px;color:#212121;font-size:28px;line-height:1.3;font-weight:600;letter-spacing:-0.6px">Configura tu acceso</h1>
                <p style="margin:0 0 12px;color:#212121;font-size:15px;line-height:1.7">Hola, %s:</p>
                <p style="margin:0;color:#525252;font-size:15px;line-height:1.8">Se ha creado tu cuenta en el sistema de indicaciones del Centro de Salud Acapulco. Para comenzar, establece tu contraseña.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:28px 0 20px"><tr>
                <td align="center" bgcolor="#212121" style="border-radius:6px;mso-padding-alt:14px 24px">
                <a href="%s" style="display:inline-block;padding:14px 24px;color:#ffffff;font-size:14px;line-height:20px;font-weight:bold;text-decoration:none;border:1px solid #212121;border-radius:6px">Crear mi contraseña</a>
                </td></tr></table>
                <p style="margin:0;color:#737373;font-size:12px;line-height:1.7">El enlace vence en %d horas y solo puede utilizarse una vez.</p>
                <p style="margin:28px 0 0;color:#737373;font-size:12px;line-height:1.7">Si el botón no funciona, copia y pega esta dirección en tu navegador:</p>
                <p style="margin:6px 0 0;font-size:12px;line-height:1.8;word-break:break-all;overflow-wrap:anywhere"><a href="%s" style="color:#525252;text-decoration:underline;word-break:break-all">%s</a></p>
                </td></tr>
                <tr><td style="padding:24px 0 0;border-top:1px solid #e9e9e9">
                <p style="margin:0 0 20px;color:#737373;font-size:12px;line-height:1.7">Si no esperabas esta invitación, puedes ignorar este mensaje o comunicarte con el administrador.</p>
                <table role="presentation" cellpadding="0" cellspacing="0"><tr><td width="3" bgcolor="#11ed85" style="width:3px;font-size:0">&nbsp;</td><td style="padding-left:10px;color:#525252;font-size:11px;line-height:1.6">ADARK Solutions<br><span style="color:#737373">Notificación automática · No respondas a este correo.</span></td></tr></table>
                </td></tr></table></td></tr></table></body></html>
                """.formatted(name, url, expiryHours, url, url));
            helper.addInline("adark-logo", new ClassPathResource("mail/adark-logo.png"), "image/png");
            sender.send(message);
        } catch (Exception exception) {
            // Do not attach SMTP exceptions: they may contain the message or its private link.
            throw unavailable();
        }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "No se pudo enviar la invitación. Revisa la configuración de correo e intenta nuevamente.");
    }
}
