# MySQL 预算与金额迁移

先在测试库从备份演练并核对表名、列名、默认值及外键。正式迁移前备份数据库，暂停写入。MySQL DDL 可能自动提交。迁移未完成前禁用 Hibernate 自动改表，使用 spring.jpa.hibernate.ddl-auto=validate。代码没有自动运行以下 SQL。

## 1. 检查现有数据

```sql
SHOW CREATE TABLE budget;
SHOW CREATE TABLE income;
SHOW CREATE TABLE expense;
SELECT user_id,category_id,`year`,`month`,COUNT(*) AS n,
       GROUP_CONCAT(id ORDER BY id) AS ids
FROM budget GROUP BY user_id,category_id,`year`,`month` HAVING COUNT(*)>1;
SELECT id FROM budget WHERE user_id IS NULL OR category_id IS NULL
  OR `year` IS NULL OR `month` IS NULL OR `month` NOT BETWEEN 1 AND 12;
SELECT 'budget' AS source,id,amount FROM budget WHERE ABS(amount)>=1e17 OR amount<>ROUND(amount,2)
UNION ALL SELECT 'expense',id,amount FROM expense WHERE ABS(amount)>=1e17 OR amount<>ROUND(amount,2)
UNION ALL SELECT 'income',id,amount FROM income WHERE ABS(amount)>=1e17 OR amount<>ROUND(amount,2);
```

任何查询发现异常都先停下核对。将冲突记录另表归档并由账本负责人确认有效预算，修正异常金额，复查无重复后再建约束。最大 ID 只是旧数据临时报表的选择规则，不能证明记录最后修改时间。不要据此自动删除。新逻辑将同一用户、分类、年和月视为一笔预算，重复提交更新已有记录。

## 2. 按实际表结构调整并执行一次

以下示例假设金额原列允许 NULL 且无其他属性。若有 NOT NULL、默认值或注释，请在 MODIFY 中保留。已有等价约束时跳过最后一句。

```sql
ALTER TABLE budget MODIFY amount DECIMAL(19,2);
ALTER TABLE income MODIFY amount DECIMAL(19,2);
ALTER TABLE expense MODIFY amount DECIMAL(19,2);
ALTER TABLE budget ADD CONSTRAINT uq_budget_period UNIQUE (user_id,category_id,`year`,`month`);
```

## 3. 验证

核对迁移前后各表行数、每用户每月收支及预算。部署后验证 0.10 + 0.20 等于 0.30、预算 0.29 会超支、同一预算再次保存只产生一行、非法日期返回 400。若验证失败，保持停写并从已验证的备份恢复数据库和原应用版本。
