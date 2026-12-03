package com.dulich.ticketmanagement.support;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MoneyFormatterTest {
    private final MoneyFormatter money=new MoneyFormatter();

    @ParameterizedTest
    @CsvSource(value={
        "1620000.25|1.620.000,25",
        "1620000.00|1.620.000",
        "0.01|0,01",
        "0.00|0",
        "-12345.67|-12.345,67",
        "9999999999999999.99|9.999.999.999.999.999,99"
    },delimiter='|')
    void formatsStoredAmountsWithoutRoundingOrDoubleConversion(String amount,String expected) {
        assertEquals(expected,money.number(new BigDecimal(amount)));
    }

    @Test void currencySuffixDoesNotForceFractionalZeros(){
        assertEquals("120.000,1 đ",money.vnd(new BigDecimal("120000.10")));
        assertEquals("0 đ",money.vnd(null));
    }
}
