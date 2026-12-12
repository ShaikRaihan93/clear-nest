package com.household.planner

import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import static org.assertj.core.api.Assertions.*

class LoanMathTest {
    private BigDecimal n(String s) { return new BigDecimal(s); }
    @Test void indianReducingBalanceEmiAndPrincipalReconcile() {
        def emi = LoanMath.emi(n("1000000"), n("8.5"), 240)
        assertThat(emi).isEqualByComparingTo("8678.23")
        def p = LoanMath.project(n("1000000"),n("8.5"),emi,LocalDate.of(2027,1,5),n("0"),n("0"))
        assertThat(p.months()).isBetween(240,241)
        assertThat(p.schedule().get(0).interest()).isEqualByComparingTo("7083.33")
        assertThat(p.schedule().get(p.schedule().size()-1).balance()).isZero()
        assertThat(p.schedule().stream().map(LoanMath.Row::principal).reduce(BigDecimal.ZERO,BigDecimal::add)).isEqualByComparingTo("1000000")
        assertThat(p.totalPayment()).isEqualByComparingTo(n("1000000").add(p.interest()))
    }
    @Test void prepaymentsReduceInterestAndTenure() {
        def emi=LoanMath.emi(n("4500000"),n("8.5"),240)
        def base=LoanMath.project(n("4500000"),n("8.5"),emi,LocalDate.of(2027,1,5),n("0"),n("0"))
        def extra=LoanMath.project(n("4500000"),n("8.5"),emi,LocalDate.of(2027,1,5),n("100000"),n("5000"))
        assertThat(extra.months()).isLessThan(base.months())
        assertThat(extra.interest()).isLessThan(base.interest())
        assertThat(extra.totalPayment()).isEqualByComparingTo(n("4500000").add(extra.interest()))
    }
    @Test void zeroInterestAndFullPayoffHaveNoUnexpectedInterest() {
        assertThat(LoanMath.emi(n("12000"),n("0"),12)).isEqualByComparingTo("1000")
        def p=LoanMath.project(n("12000"),n("0"),n("1000"),LocalDate.now(),n("12000"),n("0"))
        assertThat(p.months()).isZero()
        assertThat(p.totalPayment()).isEqualByComparingTo("12000")
        assertThat(p.interest()).isZero()
    }
    @Test void dailyInterestUsesActualDaysAndPrepaymentPreservesAlreadyAccruedInterest() {
        def start=LocalDate.of(2027,1,1); def due=LocalDate.of(2027,2,1)
        def before=LoanMath.dailyInterest(n("100000"),n("12"),start,LocalDate.of(2027,1,16))
        def p=LoanMath.project(n("100000"),n("12"),n("10000"),due,n("50000"),n("0"),"DAILY",LocalDate.of(2027,1,16),before)
        // 15 days on 100,000 + 16 days on 50,000, at 12% / 365.
        assertThat(p.schedule().get(0).interest()).isEqualByComparingTo("756.16")
        assertThat(p.totalPayment()).isEqualByComparingTo(n("100000").add(p.interest()))
    }
    @Test void dailyAccrualCountsLeapDayAndCapsLastEmi() {
        def p=LoanMath.project(n("1000"),n("12"),n("2000"),LocalDate.of(2028,3,1),n("0"),n("0"),"DAILY",LocalDate.of(2028,2,1),n("0"))
        assertThat(p.schedule().get(0).interest()).isEqualByComparingTo("9.53")
        assertThat(p.totalPayment()).isEqualByComparingTo("1009.53")
        assertThat(p.schedule().get(0).balance()).isZero()
    }
    @Test void refusesNegativeAmortization() {
        assertThatThrownBy(()->LoanMath.project(n("1000000"),n("12"),n("5000"),LocalDate.now(),n("0"),n("0"))).isInstanceOf(IllegalArgumentException.class)
    }
}
