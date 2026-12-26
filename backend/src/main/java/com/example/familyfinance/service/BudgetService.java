package com.example.familyfinance.service;

import java.math.BigDecimal;
import com.example.familyfinance.entity.Budget;
import com.example.familyfinance.entity.Category;
import com.example.familyfinance.entity.Expense;
import com.example.familyfinance.entity.User;
import com.example.familyfinance.repository.BudgetRepository;
import com.example.familyfinance.repository.ExpenseRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;

@Service
public class BudgetService {

    @Autowired
    private BudgetRepository budgetRepository;

    @Autowired
    private ExpenseRepository expenseRepository;

    /**
     * 设置预算
     */
    @Transactional
    public Budget setBudget(Budget budget) {
        Integer userId = budget.getUser().getId();
        int month = budget.getMonth();
        if (month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "月份应为 1 至 12");
        }
        if (budget.getId() != null) {
            budgetRepository.findById(budget.getId())
                    .filter(b -> b.getUser().getId().equals(userId))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "预算不存在"));
        }
        List<Budget> matches = budgetRepository
                .findByUser_IdAndYearAndMonth(userId, budget.getYear(), month).stream()
                .filter(b -> b.getCategory() != null &&
                        b.getCategory().getId().equals(budget.getCategory().getId())).toList();
        if (matches.size() > 1 || (!matches.isEmpty() && budget.getId() != null &&
                !budget.getId().equals(matches.get(0).getId()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该分类当月已有其他预算");
        }
        if (!matches.isEmpty()) budget.setId(matches.get(0).getId());
        try {
            return budgetRepository.saveAndFlush(budget);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "预算数据冲突，请刷新后重试", ex);
        }
    }

    // 迁移前存在重复记录时，各报表临时按最大 ID 取一条，不删除历史数据。
    private Map<Long, Budget> byCategory(Integer userId, int year, int month) {
        Map<Long, Budget> result = new LinkedHashMap<>();
        for (Budget b : budgetRepository.findByUser_IdAndYearAndMonth(userId, year, month)) {
            if (b.getCategory() != null) {
                result.merge(b.getCategory().getId(), b, (x,y) -> x.getId() > y.getId() ? x : y);
            }
        }
        return result;
    }

    private static BigDecimal amount(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public boolean isOverBudget(Category category, User user, int year, int month) {
        if (category == null) return false;
        Budget budget = byCategory(user.getId(), year, month).get(category.getId());
        if (budget == null) return false;
        BigDecimal spent = expenseRepository.findByCategoryAndUserAndMonth(category, user, year, month)
                .stream().map(e -> amount(e.getAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        return spent.compareTo(amount(budget.getAmount())) > 0;
    }

    public List<Map<String, Object>> getYearlyBudgetAndExpense(Integer userId, int year) {
        List<Map<String, Object>> result = new ArrayList<>();
        List<Expense> allExpenses = expenseRepository.findByUserId(userId);

        for (int month = 1; month <= 12; month++) {
            final int currentMonth = month;

            // 预算总额
            BigDecimal budget = byCategory(userId, year, month).values().stream()
                    .map(b -> amount(b.getAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);

            // 支出总额
            BigDecimal spent = allExpenses.stream()
                    .filter(e -> e.getDate() != null)
                    .filter(e -> {
                        LocalDate d = new java.sql.Date(e.getDate().getTime()).toLocalDate();
                        return d.getYear() == year && d.getMonthValue() == currentMonth;
                    })
                    .map(e -> amount(e.getAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);

            Map<String, Object> data = new HashMap<>();
            data.put("month", currentMonth);
            data.put("budget", budget);
            data.put("spent", spent);
            result.add(data);
        }
        return result;
    }

    /**
     * 月度预算和支出统计（按分类汇总）
     */
    public List<Map<String, Object>> getMonthlyBudgetAndExpenseByCategory(Integer userId, int year, int month) {
        List<Map<String, Object>> result = new ArrayList<>();
        Map<Long, Budget> budgets = byCategory(userId, year, month);
        Map<Long, Category> categories = new LinkedHashMap<>();
        budgets.forEach((id,b) -> categories.put(id, b.getCategory()));
        Map<Long, BigDecimal> spending = new HashMap<>();
        LocalDate start = LocalDate.of(year, month, 1);
        for (Expense e : expenseRepository.findByUserIdAndDateBetween(userId,
                java.sql.Date.valueOf(start), java.sql.Date.valueOf(start.plusMonths(1).minusDays(1)))) {
            Category category = e.getCategory();
            Long id = category == null ? null : category.getId();
            categories.putIfAbsent(id, category);
            spending.merge(id, amount(e.getAmount()), BigDecimal::add);
        }
        categories.forEach((id, category) -> {
            Budget budget = budgets.get(id);
            Map<String, Object> row = new HashMap<>();
            row.put("category", category == null || category.getName() == null ? "未知分类" : category.getName());
            row.put("budget", budget == null ? BigDecimal.ZERO : amount(budget.getAmount()));
            row.put("expense", spending.getOrDefault(id, BigDecimal.ZERO));
            result.add(row);
        });
        return result;
    }
}
