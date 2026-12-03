package com.dulich.ticketmanagement.support;

import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** Presentation only: preserve stored precision without changing monetary values. */
@Component("moneyFormatter")
public class MoneyFormatter {
    private static final Locale VIETNAMESE=Locale.forLanguageTag("vi-VN");

    public String number(BigDecimal amount) {
        BigDecimal value=amount==null?BigDecimal.ZERO:amount;
        NumberFormat format=NumberFormat.getNumberInstance(VIETNAMESE);
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(Math.max(0,value.stripTrailingZeros().scale()));
        return format.format(value);
    }

    public String vnd(BigDecimal amount) { return number(amount)+" đ"; }
}
