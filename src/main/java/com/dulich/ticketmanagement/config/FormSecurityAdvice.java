package com.dulich.ticketmanagement.config;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(basePackages = "com.dulich.ticketmanagement.controller")
public class FormSecurityAdvice {
    @ModelAttribute
    public void prepareFormToken(CsrfToken token) {
        // The shared footer renders a POST form after the response may have been flushed.
        token.getToken();
    }
}
