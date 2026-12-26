package com.example.familyfinance.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class EntryInput {
    private EntryInput() {}

    static java.sql.Date date(Object raw) {
        try {
            LocalDate value = LocalDate.parse(String.valueOf(raw));
            if (value.getYear() < 1000 || value.getYear() > 9999) throw new IllegalArgumentException();
            return java.sql.Date.valueOf(value);
        } catch (DateTimeParseException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效日期 yyyy-MM-dd");
        }
    }

    static BigDecimal amount(Object raw) {
        try {
            BigDecimal value = new BigDecimal(String.valueOf(raw));
            if ((long)value.precision() - value.scale() > 17) throw new ArithmeticException();
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException | NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "金额最多 17 位整数和 2 位小数");
        }
    }
}
