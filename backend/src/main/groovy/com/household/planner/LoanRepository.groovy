package com.household.planner
import org.springframework.data.jpa.repository.JpaRepository
public interface LoanRepository extends JpaRepository<Loan, Long> {
    java.util.List<Loan> findByOwnerIdOrderByIdAsc(Long ownerId)
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select l from Loan l where l.id = :id")
    java.util.Optional<Loan> lockById(@org.springframework.data.repository.query.Param("id") Long id)
}
