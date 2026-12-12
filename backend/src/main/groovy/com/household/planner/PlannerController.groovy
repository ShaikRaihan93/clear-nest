package com.household.planner

import jakarta.validation.Valid
import jakarta.validation.constraints.*
import java.math.BigDecimal
import java.time.LocalDate
import java.util.*
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.web.bind.MethodArgumentNotValidException

@RestController
@RequestMapping("/api")
public class PlannerController {
    private final PlannerService service
    public PlannerController(PlannerService service) { this.service = service; }
    @groovy.transform.TupleConstructor
    static class LoanInput {
        @NotBlank @Size(max=100) String name
        @NotBlank @Size(max=100) String lender
        @NotNull @Pattern(regexp="HOME|CAR|PERSONAL|EDUCATION|OTHER") String category
        @NotNull @DecimalMin("100") @DecimalMax("999999999999") @Digits(integer=12,fraction=2) BigDecimal principal
        @NotNull @DecimalMin("0") @DecimalMax("60") @Digits(integer=2,fraction=4) BigDecimal annualRate
        @Min(1) @Max(600) int termMonths
        @DecimalMin("0.01") @DecimalMax("999999999999") @Digits(integer=12,fraction=2) BigDecimal emi
        @NotNull LocalDate firstPaymentDate
        @NotNull @PastOrPresent LocalDate openingDate
        @NotNull @Pattern(regexp="MONTHLY|DAILY") String interestMethod
        @Min(0) @Max(30) int reminderDays
        String name() { this.name }
        String lender() { this.lender }
        String category() { this.category }
        BigDecimal principal() { this.principal }
        BigDecimal annualRate() { this.annualRate }
        int termMonths() { this.termMonths }
        BigDecimal emi() { this.emi }
        LocalDate firstPaymentDate() { this.firstPaymentDate }
        LocalDate openingDate() { this.openingDate }
        String interestMethod() { this.interestMethod }
        int reminderDays() { this.reminderDays }
    }
    @groovy.transform.TupleConstructor
    static class PaymentInput {
        @NotNull @Pattern(regexp="EMI|EXTRA") String type
        @NotNull @DecimalMin("0.01") @DecimalMax("999999999999") @Digits(integer=12,fraction=2) BigDecimal amount
        @NotNull @PastOrPresent LocalDate paidOn
        @NotNull @Size(max=250) String note
        String type() { this.type }
        BigDecimal amount() { this.amount }
        LocalDate paidOn() { this.paidOn }
        String note() { this.note }
    }
    @groovy.transform.TupleConstructor
    static class ScenarioInput {
        @NotNull @DecimalMin("0") @DecimalMax("999999999999") @Digits(integer=12,fraction=2) BigDecimal oneTime
        @NotNull @DecimalMin("0") @DecimalMax("999999999999") @Digits(integer=12,fraction=2) BigDecimal monthlyExtra
        BigDecimal oneTime() { this.oneTime }
        BigDecimal monthlyExtra() { this.monthlyExtra }
    }
    @GetMapping("/loans") public List<PlannerService.LoanView> list() { return service.all(); }
    @PostMapping("/loans") @ResponseStatus(HttpStatus.CREATED)
    public PlannerService.LoanView create(@Valid @RequestBody LoanInput input) { return service.create(input); }
    @PutMapping("/loans/{id}")
    public PlannerService.LoanView update(@PathVariable Long id,@Valid @RequestBody LoanInput input){return service.update(id,input);}
    @groovy.transform.TupleConstructor
    static class GoalInput {
        @NotNull @FutureOrPresent LocalDate targetDate
        LocalDate targetDate() { this.targetDate }
    }
    @PutMapping("/loans/{id}/goal") public PlannerService.LoanView goal(@PathVariable Long id,@Valid @RequestBody GoalInput input){return service.saveGoal(id,input.targetDate());}
    @PostMapping("/loans/{id}/target-plan") public Map<String,Object> target(@PathVariable Long id,@Valid @RequestBody GoalInput input){
        return GoalPlanner.plan(service.view(service.loan(id)),input.targetDate())
    }
    @DeleteMapping("/loans/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { service.delete(id); }
    @PostMapping("/loans/{id}/payments") @ResponseStatus(HttpStatus.CREATED)
    public Payment payment(@PathVariable Long id, @Valid @RequestBody PaymentInput input) { return service.record(id, input); }
    @DeleteMapping("/loans/{id}/payments/{paymentId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void undo(@PathVariable Long id, @PathVariable Long paymentId) { service.undo(id, paymentId); }
    @PostMapping("/loans/{id}/scenarios")
    public Map<String, Object> scenario(@PathVariable Long id, @Valid @RequestBody ScenarioInput input) {
        def current = service.view(service.loan(id))
        def forecast = LoanMath.project(current.balance(), current.loan().annualRate, current.loan().emi,
            current.forecastStartDate(), input.oneTime(), input.monthlyExtra(), current.loan().interestMethod,
            LocalDate.now().isAfter(current.accrualDate()) ? LocalDate.now() : current.accrualDate(),
            current.accruedInterest().add(current.loan().interestMethod.equals("DAILY")
                ? LoanMath.dailyInterest(current.balance(), current.loan().annualRate, current.accrualDate(), LocalDate.now()) : BigDecimal.ZERO))
        return Map.of("baseline", current.forecast(), "scenario", forecast,
            "interestSaved", current.forecast().interest().subtract(forecast.interest()),
            "monthsSaved", current.forecast().months() - forecast.months())
    }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String,String> invalid(IllegalArgumentException e) { return Map.of("message", e.getMessage()); }
    @ExceptionHandler(MethodArgumentNotValidException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String,String> validation(MethodArgumentNotValidException e) {
        def error = e.getBindingResult().getFieldErrors().get(0)
        return Map.of("message", error.getField() + ": " + error.getDefaultMessage())
    }
}
