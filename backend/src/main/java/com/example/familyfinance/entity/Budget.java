package com.example.familyfinance.entity;

import java.math.BigDecimal;
import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uq_budget_period",
        columnNames = {"user_id", "category_id", "year", "month"}))
@Data
public class Budget {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(precision = 19, scale = 2)
    private BigDecimal amount; // 预算金额

    @ManyToOne(fetch = FetchType.EAGER)
    private Category category; // 对应分类

    @ManyToOne
    private User user;

    private Integer year;
    private Integer month;
}
