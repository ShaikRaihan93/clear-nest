package com.household.planner

import java.math.*
import java.time.LocalDate
import java.util.*

public final class LoanMath {
    private LoanMath() {}
    public static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    public static BigDecimal rate(BigDecimal annualRate) { return annualRate.divide(new BigDecimal("1200"), 16, RoundingMode.HALF_UP); }
    public static BigDecimal emi(BigDecimal principal, BigDecimal annualRate, int months) {
        double r = annualRate.doubleValue() / 1200
        return money(r == 0 ? principal.divide(BigDecimal.valueOf(months), 16, RoundingMode.HALF_UP)
            : BigDecimal.valueOf(principal.doubleValue() * r / (1 - Math.pow(1 + r, -months))))
    }
    public static BigDecimal dailyInterest(BigDecimal balance, BigDecimal annualRate, LocalDate from, LocalDate to) {
        long days = Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(from, to))
        return balance.multiply(annualRate).multiply(BigDecimal.valueOf(days)).divide(new BigDecimal("36500"), 16, RoundingMode.HALF_UP)
    }
    public static record Row(int month, LocalDate date, BigDecimal opening, BigDecimal emi, BigDecimal extra,
                      BigDecimal interest, BigDecimal principal, BigDecimal balance) {}
    public static record Projection(int months, LocalDate payoffDate, BigDecimal interest, BigDecimal totalPayment,
                             List<Row> schedule) {}
    public static Projection project(BigDecimal opening, BigDecimal annualRate, BigDecimal emi,
                                     LocalDate nextDate, BigDecimal oneTime, BigDecimal monthlyExtra) {
        return project(opening, annualRate, emi, nextDate, oneTime, monthlyExtra, "MONTHLY", nextDate.minusMonths(1), BigDecimal.ZERO)
    }
    public static Projection project(BigDecimal opening, BigDecimal annualRate, BigDecimal emi,
                                     LocalDate nextDate, BigDecimal oneTime, BigDecimal monthlyExtra,
                                     String method, LocalDate accrualDate, BigDecimal accruedInterest) {
        BigDecimal balance = money(opening), interestTotal = BigDecimal.ZERO, total = BigDecimal.ZERO
        List<Row> rows = new ArrayList<>()
        BigDecimal upfront = oneTime.min(balance)
        balance = balance.subtract(upfront)
        total = total.add(upfront)
        for (int i = 0; (balance.signum() > 0 || accruedInterest.signum() > 0) && i < 1200; i++) {
            LocalDate date = nextDate.plusMonths(i)
            BigDecimal interest = method.equals("DAILY")
                ? money(dailyInterest(balance, annualRate, accrualDate, date).add(accruedInterest))
                : money(balance.multiply(rate(annualRate)))
            accrualDate = date
            accruedInterest = BigDecimal.ZERO
            BigDecimal installment = emi.min(balance.add(interest))
            if (installment.compareTo(interest) < 0 || (balance.signum() > 0 && installment.compareTo(interest) == 0)) throw new IllegalArgumentException("EMI must exceed monthly interest.")
            BigDecimal extra = monthlyExtra.min(balance.add(interest).subtract(installment))
            BigDecimal principal = installment.add(extra).subtract(interest)
            BigDecimal closing = money(balance.subtract(principal))
            rows.add(new Row(i + 1, nextDate.plusMonths(i), balance, installment, extra, interest, principal, closing))
            balance = closing
            interestTotal = interestTotal.add(interest)
            total = total.add(installment).add(extra)
        }
        if (balance.signum() > 0) throw new IllegalArgumentException("Repayment exceeds 100 years. Increase the EMI.")
        return new Projection(rows.size(), rows.isEmpty() ? LocalDate.now() : rows.get(rows.size()-1).date(),
            money(interestTotal), money(total), rows)
    }
}
