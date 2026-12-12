CREATE TABLE loans (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    lender VARCHAR(100) NOT NULL,
    category VARCHAR(20) NOT NULL,
    principal DECIMAL(16,2) NOT NULL,
    annual_rate DECIMAL(7,4) NOT NULL,
    term_months INT NOT NULL,
    emi DECIMAL(16,2) NOT NULL,
    first_payment_date DATE NOT NULL,
    opening_date DATE NOT NULL,
    interest_method VARCHAR(10) NOT NULL,
    reminder_days INT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE payments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    loan_id BIGINT NOT NULL,
    type VARCHAR(10) NOT NULL,
    amount DECIMAL(16,2) NOT NULL,
    principal_part DECIMAL(16,2) NOT NULL,
    interest_part DECIMAL(16,2) NOT NULL,
    paid_on DATE NOT NULL,
    note VARCHAR(250) NOT NULL,
    CONSTRAINT fk_payment_loan FOREIGN KEY (loan_id) REFERENCES loans(id) ON DELETE CASCADE
);
CREATE INDEX idx_payment_loan ON payments(loan_id, id);
