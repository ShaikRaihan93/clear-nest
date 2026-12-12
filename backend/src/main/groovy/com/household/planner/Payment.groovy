package com.household.planner

import jakarta.persistence.*
import java.math.BigDecimal
import java.time.LocalDate

@Entity
@Table(name = "payments")
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id
    public Long loanId
    public String type
    public BigDecimal amount
    public BigDecimal principalPart
    public BigDecimal interestPart
    public LocalDate paidOn
    public String note
    protected Payment() {}
}
