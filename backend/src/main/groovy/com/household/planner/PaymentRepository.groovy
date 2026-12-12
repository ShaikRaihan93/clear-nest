package com.household.planner
import java.util.List
import org.springframework.data.jpa.repository.JpaRepository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByLoanIdOrderByIdAsc(Long loanId)
    void deleteByLoanId(Long loanId)
}
