package com.example.shopping.requestForQuotation.service.impl;

import java.util.Locale;

import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import com.example.shopping.integration.mail.service.MailService;
import com.example.shopping.requestForQuotation.service.RfqSelectionEmailService;

import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = lombok.AccessLevel.PRIVATE, makeFinal = true)
public class RfqSelectionEmailServiceImpl implements RfqSelectionEmailService {

    MailService mailService;
    TemplateEngine templateEngine;

    @Override
    public void sendSelectionAccepted(String recipientEmail, String supplierName, String rfqCode, String rfqTitle) {
        Context context = new Context(Locale.forLanguageTag("vi-VN"));
        context.setVariable("supplierName", supplierName);
        context.setVariable("rfqCode", rfqCode);
        context.setVariable("rfqTitle", rfqTitle);

        String html = templateEngine.process("mail/rfq-selection-accepted", context);
        mailService.sendHtmlMail(
                recipientEmail,
                "Kết quả lựa chọn NCC " + rfqCode + " — Trúng chọn",
                html
        );
    }

    @Override
    public void sendSelectionRejected(String recipientEmail, String supplierName, String rfqCode, String rfqTitle) {
        Context context = new Context(Locale.forLanguageTag("vi-VN"));
        context.setVariable("supplierName", supplierName);
        context.setVariable("rfqCode", rfqCode);
        context.setVariable("rfqTitle", rfqTitle);

        String html = templateEngine.process("mail/rfq-selection-rejected", context);
        mailService.sendHtmlMail(
                recipientEmail,
                "Kết quả lựa chọn NCC " + rfqCode + " — Không trúng chọn",
                html
        );
    }
}
