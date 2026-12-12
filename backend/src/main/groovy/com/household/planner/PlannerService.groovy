package com.household.planner

import java.math.BigDecimal
import java.time.LocalDate
import java.util.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import static com.household.planner.LoanMath.*
import com.household.planner.LoanMath.Projection

@Service
@Transactional
public class PlannerService {
    private final LoanRepository loans
    private final PaymentRepository payments
    private final CurrentUser current
    public PlannerService(LoanRepository loans, PaymentRepository payments, CurrentUser current) { this.loans = loans; this.payments = payments; this.current=current; }
    public Loan loan(Long id) { return loans.findById(id).filter(l->current.id().equals(l.ownerId)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Loan not found.")); }
    public static record LoanView(Loan loan, BigDecimal balance, BigDecimal principalPaid, BigDecimal interestPaid,
                           BigDecimal extraPaid, LocalDate nextDueDate, LocalDate forecastStartDate, LocalDate accrualDate, BigDecimal accruedInterest, BigDecimal nextEmiAmount, int emiPaid, List<Payment> payments,
                           Projection forecast) {}
    public LoanView view(Loan loan) {
        List<Payment> history = payments.findByLoanIdOrderByIdAsc(loan.id)
        BigDecimal principalPaid = history.stream().map(p -> p.principalPart).reduce(BigDecimal.ZERO, BigDecimal::add)
        BigDecimal interestPaid = history.stream().map(p -> p.interestPart).reduce(BigDecimal.ZERO, BigDecimal::add)
        BigDecimal extraPaid = history.stream().filter(p -> p.type.equals("EXTRA")).map(p -> p.amount).reduce(BigDecimal.ZERO, BigDecimal::add)
        int emiPaid = (int) history.stream().filter(p -> p.type.equals("EMI")).count()
        BigDecimal balance = money(loan.principal.subtract(principalPaid))
        LocalDate due = loan.firstPaymentDate.plusMonths(emiPaid)
        LocalDate anchor = loan.openingDate
        BigDecimal rolling = loan.principal, accrued = BigDecimal.ZERO
        for (Payment p : history) {
            if (loan.interestMethod.equals("DAILY")) accrued = accrued.add(dailyInterest(rolling, loan.annualRate, anchor, p.paidOn))
            if (p.type.equals("EMI")) accrued = BigDecimal.ZERO
            rolling = rolling.subtract(p.principalPart); anchor = p.paidOn
        }
        LocalDate start = due.isBefore(LocalDate.now()) ? LocalDate.now() : due
        Projection projection = project(balance, loan.annualRate, loan.emi, start, BigDecimal.ZERO, BigDecimal.ZERO,
            loan.interestMethod, anchor, accrued)
        BigDecimal nextEmi = loan.emi.min(balance.add(loan.interestMethod.equals("DAILY")
            ? money(accrued.add(dailyInterest(balance, loan.annualRate, anchor, LocalDate.now()))) : money(balance.multiply(rate(loan.annualRate)))))
        return new LoanView(loan, balance, money(principalPaid), money(interestPaid), money(extraPaid), due, start, anchor, accrued, nextEmi, emiPaid,
            history, projection)
    }
    public List<LoanView> all() { return loans.findByOwnerIdOrderByIdAsc(current.id()).stream().map(this::view).toList(); }
    public LoanView create(PlannerController.LoanInput input) {
        if (!input.firstPaymentDate().isAfter(input.openingDate())) throw new IllegalArgumentException("First EMI date must be after the opening balance date.")
        Loan loan = new Loan(); loan.ownerId=current.id()
        loan.name = input.name().trim(); loan.lender = input.lender().trim(); loan.category = input.category()
        loan.principal = money(input.principal()); loan.annualRate = input.annualRate(); loan.termMonths = input.termMonths()
        loan.emi = input.emi() == null ? emi(loan.principal, loan.annualRate, loan.termMonths) : money(input.emi())
        loan.openingDate = input.openingDate(); loan.interestMethod = input.interestMethod()
        loan.firstPaymentDate = input.firstPaymentDate(); loan.reminderDays = input.reminderDays()
        return view(loans.save(loan))
    }
    public LoanView update(Long id, PlannerController.LoanInput input) {
        Loan loan=loans.lockById(id).filter(l->current.id().equals(l.ownerId)).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Loan not found."))
        boolean history=!payments.findByLoanIdOrderByIdAsc(id).isEmpty()
        BigDecimal newEmi=input.emi()==null?emi(input.principal(),input.annualRate(),input.termMonths()):money(input.emi())
        if(history && (loan.principal.compareTo(input.principal())!=0 || loan.annualRate.compareTo(input.annualRate())!=0
            || loan.termMonths!=input.termMonths() || loan.emi.compareTo(newEmi)!=0 || !loan.openingDate.equals(input.openingDate())
            || !loan.firstPaymentDate.equals(input.firstPaymentDate()) || !loan.interestMethod.equals(input.interestMethod())))
            throw new IllegalArgumentException("Financial terms cannot be changed after payments are logged. Undo payments first to correct these terms.")
        if(!input.firstPaymentDate().isAfter(input.openingDate()))throw new IllegalArgumentException("First EMI date must be after the opening balance date.")
        loan.name=input.name().trim();loan.lender=input.lender().trim();loan.category=input.category();loan.reminderDays=input.reminderDays()
        if(!history){loan.principal=money(input.principal());loan.annualRate=input.annualRate();loan.termMonths=input.termMonths();loan.emi=newEmi
            loan.openingDate=input.openingDate();loan.firstPaymentDate=input.firstPaymentDate();loan.interestMethod=input.interestMethod();}
        return view(loans.save(loan))
    }
    public LoanView saveGoal(Long id,LocalDate target) {
        if(target.isAfter(LocalDate.now().plusYears(50)))throw new IllegalArgumentException("Choose a target within the next 50 years.")
        Loan loan=loans.lockById(id).filter(l->current.id().equals(l.ownerId)).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Loan not found."))
        loan.targetDate=target;return view(loans.save(loan))
    }
    public Payment record(Long id, PlannerController.PaymentInput input) {
        // Lock the loan so concurrent payment submissions cannot overspend its balance.
        Loan loan = loans.lockById(id).filter(l->current.id().equals(l.ownerId)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Loan not found."))
        LoanView current = view(loan)
        if (current.balance.signum() <= 0 && current.accruedInterest.signum() <= 0) throw new IllegalArgumentException("This loan is already closed.")
        if (input.paidOn().isBefore(loan.openingDate)) throw new IllegalArgumentException("Payment date must be on or after the opening balance date.")
        if (!current.payments.isEmpty() && input.paidOn().isBefore(current.payments.get(current.payments.size()-1).paidOn))
            throw new IllegalArgumentException("Payment date must be on or after the most recent payment. Undo that payment first to correct history.")
        Payment payment = new Payment(); payment.loanId = id; payment.type = input.type(); payment.paidOn = input.paidOn(); payment.note = input.note().trim()
        payment.interestPart = input.type().equals("EMI") ? loan.interestMethod.equals("DAILY") ? money(current.accruedInterest.add(dailyInterest(current.balance, loan.annualRate, current.accrualDate, input.paidOn()))) : money(current.balance.multiply(rate(loan.annualRate))) : new BigDecimal("0.00")
        BigDecimal expected = loan.emi.min(current.balance.add(payment.interestPart))
        payment.amount = input.type().equals("EMI") ? expected : money(input.amount())
        if (payment.amount.compareTo(current.balance.add(payment.interestPart)) > 0) throw new IllegalArgumentException("Payment exceeds the remaining balance.")
        if (payment.amount.compareTo(payment.interestPart) < 0) throw new IllegalArgumentException("Accrued interest exceeds the EMI. Contact your lender or correct the payment date.")
        payment.principalPart = payment.amount.subtract(payment.interestPart)
        return payments.save(payment)
    }
    public void undo(Long id, Long paymentId) {
        loan(id)
        loans.lockById(id)
        List<Payment> history = payments.findByLoanIdOrderByIdAsc(id)
        if (history.isEmpty() || !history.get(history.size()-1).id.equals(paymentId))
            throw new IllegalArgumentException("Only the latest payment can be undone, to keep the balance history accurate.")
        payments.delete(history.get(history.size()-1))
    }
    public void delete(Long id) { Loan loan = loans.lockById(id).filter(l->current.id().equals(l.ownerId)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Loan not found.")); payments.deleteByLoanId(id); loans.delete(loan); }
}
