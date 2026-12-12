package com.household.planner

import java.math.*
import java.time.LocalDate
import java.util.*
import static com.household.planner.LoanMath.*
import com.household.planner.LoanMath.Projection

public final class GoalPlanner {
    private GoalPlanner() {}
    public static Map<String,Object> plan(PlannerService.LoanView v,LocalDate target) {
        if(target.isBefore(LocalDate.now()) || target.isAfter(LocalDate.now().plusYears(50)))throw new IllegalArgumentException("Choose a target from today through the next 50 years.")
        BigDecimal accrued=v.accruedInterest().add(v.loan().interestMethod.equals("DAILY")?dailyInterest(v.balance(),v.loan().annualRate,v.accrualDate(),LocalDate.now()):BigDecimal.ZERO)
        BigDecimal settlement=money(v.balance().add(accrued))
        boolean onTrack=v.forecast().months()==0 || !v.forecast().payoffDate().isAfter(target)
        if(target.isBefore(v.forecastStartDate()) && !onTrack)
            return Map.of("onTrack",false,"beforeNextEmi",true,"targetDate",target,"settlementToday",settlement,"baseline",v.forecast())
        BigDecimal monthly=onTrack?BigDecimal.ZERO:solve(v,target,false,accrued)
        BigDecimal upfront=onTrack?BigDecimal.ZERO:solve(v,target,true,accrued)
        Projection recurring=project(v,BigDecimal.ZERO,monthly,accrued)
        Projection lump=project(v,upfront,BigDecimal.ZERO,accrued)
        return Map.ofEntries(Map.entry("onTrack",onTrack),Map.entry("beforeNextEmi",false),Map.entry("targetDate",target),
            Map.entry("settlementToday",settlement),Map.entry("baseline",v.forecast()),Map.entry("monthlyExtra",money(monthly)),
            Map.entry("requiredMonthlyPayment",money(v.loan().emi.add(monthly))),Map.entry("oneTime",money(upfront)),
            Map.entry("monthlyPlan",recurring),Map.entry("oneTimePlan",lump),
            Map.entry("monthlyInterestSaved",v.forecast().interest().subtract(recurring.interest())),
            Map.entry("oneTimeInterestSaved",v.forecast().interest().subtract(lump.interest())))
    }
    private static Projection project(PlannerService.LoanView v,BigDecimal upfront,BigDecimal extra,BigDecimal accrued) {
        return LoanMath.project(v.balance(),v.loan().annualRate,v.loan().emi,v.forecastStartDate(),upfront,extra,v.loan().interestMethod,LocalDate.now(),accrued)
    }
    private static BigDecimal solve(PlannerService.LoanView v,LocalDate target,boolean lump,BigDecimal accrued) {
        BigDecimal low=BigDecimal.ZERO,high=lump?v.balance():v.balance().add(accrued)
        for(int i=0;i<64 && high.subtract(low).compareTo(new BigDecimal("0.01"))>0;i++) {
            BigDecimal mid=low.add(high).divide(BigDecimal.valueOf(2),2,RoundingMode.HALF_UP)
            Projection p=project(v,lump?mid:BigDecimal.ZERO,lump?BigDecimal.ZERO:mid,accrued)
            if(!p.payoffDate().isAfter(target)) high=mid; else low=mid
        }
        return high.setScale(2,RoundingMode.CEILING)
    }
}
