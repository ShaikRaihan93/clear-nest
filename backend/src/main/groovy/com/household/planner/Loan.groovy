package com.household.planner

import jakarta.persistence.*
import java.math.BigDecimal
import java.time.LocalDate

@Entity
@Table(name = "loans")
public class Loan {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id
    @com.fasterxml.jackson.annotation.JsonIgnore public Long ownerId
    public String name
    public String lender
    public String category
    public BigDecimal principal
    public BigDecimal annualRate
    public int termMonths
    public BigDecimal emi
    public LocalDate firstPaymentDate
    public LocalDate openingDate
    public String interestMethod
    public int reminderDays
    public LocalDate targetDate
    protected Loan() {}
}
