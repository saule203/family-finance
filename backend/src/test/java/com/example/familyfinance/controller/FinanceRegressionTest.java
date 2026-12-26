package com.example.familyfinance.controller;

import com.example.familyfinance.entity.*;
import com.example.familyfinance.repository.*;
import com.example.familyfinance.service.BudgetService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Date;
import java.util.List;
import java.util.ArrayList;
import java.util.function.BiFunction;

class FinanceRegressionTest {
    static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    static <T> T repository(Class<T> type, BiFunction<String,Object[],Object> implementation) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> implementation.apply(method.getName(), args)));
    }

    static void inject(BudgetService service, String name, Object value) throws Exception {
        var field = BudgetService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(service, value);
    }

    @Test
    void datesAndPrecision() {
        check(EntryInput.date("2024-02-29").toString().equals("2024-02-29"));
        for (String bad : List.of("2026-02-30", "2025-02-29", "2026-01-01abc")) {
            try {
                EntryInput.date(bad);
                throw new AssertionError(bad);
            } catch (ResponseStatusException ex) { check(ex.getStatusCode().value() == 400); }
        }
        try {
            EntryInput.amount("1.001");
            throw new AssertionError();
        } catch (ResponseStatusException ex) { check(ex.getStatusCode().value() == 400); }
    }

    @Test
    void spendingAndDuplicates() throws Exception {
        User user = new User();
        user.setId(1);
        Category category = new Category();
        category.setId(2L);
        category.setName("餐饮");
        List<Budget> budgets = new ArrayList<>();
        List<Expense> expenses = new ArrayList<>();
        for (String value : List.of("0.10","0.20")) {
            Expense e = new Expense();
            e.setDate(Date.valueOf("2026-03-01"));
            e.setCategory(category);
            e.setAmount(EntryInput.amount(value));
            expenses.add(e);
        }
        BudgetService service = new BudgetService();
        inject(service, "budgetRepository", repository(BudgetRepository.class, (name,args) -> switch(name) {
            case "findByUser_IdAndYearAndMonth" -> args[2].equals(3) ? budgets : List.of();
            case "saveAndFlush" -> args[0];
            default -> throw new AssertionError(name);
        }));
        inject(service, "expenseRepository", repository(ExpenseRepository.class, (name,args) -> expenses));
        Budget previous = new Budget();
        previous.setCategory(category);
        previous.setId(10L);
        previous.setAmount(EntryInput.amount("0.10"));
        budgets.add(previous);
        Budget update = new Budget();
        update.setUser(user);
        update.setCategory(category);
        update.setMonth(3);
        update.setYear(2026);
        update.setAmount(EntryInput.amount("0.30"));
        check(service.setBudget(update).getId().equals(10L));
        update.setId(11L);
        budgets.add(update);
        check(!service.isOverBudget(category,user,2026,3));
        var rows = service.getMonthlyBudgetAndExpenseByCategory(1,2026,3);
        check(rows.size()==1 && rows.get(0).get("expense").equals(new BigDecimal("0.30")));
        var march = service.getYearlyBudgetAndExpense(1,2026).get(2);
        check(march.get("budget").equals(rows.get(0).get("budget")));
        check(march.get("spent").equals(rows.get(0).get("expense")));
        update.setAmount(EntryInput.amount("0.29"));
        check(service.isOverBudget(category,user,2026,3));
    }
}
