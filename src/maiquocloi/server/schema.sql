CREATE TABLE IF NOT EXISTS administrators (
    username VARCHAR(32) PRIMARY KEY,
    salt BINARY(16) NOT NULL,
    password_hash BINARY(32) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS accounts (
    cmnd VARCHAR(12) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    salt BINARY(16) NOT NULL,
    password_hash BINARY(32) NOT NULL,
    pin_salt BINARY(16) NULL,
    pin_hash BINARY(32) NULL,
    approved BOOLEAN NOT NULL DEFAULT 1,
    account_locked BOOLEAN NOT NULL DEFAULT 0,
    transactions_locked BOOLEAN NOT NULL DEFAULT 0,
    balance DECIMAL(15,0) NOT NULL CHECK (balance >= 0),
    interest_rate DECIMAL(5,2) NOT NULL CHECK (interest_rate BETWEEN 0 AND 100),
    INDEX idx_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    cmnd VARCHAR(12) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    amount DECIMAL(15,0) NOT NULL CHECK (amount > 0),
    type ENUM('DEPOSIT','WITHDRAW') NOT NULL,
    balance_after DECIMAL(15,0) NOT NULL CHECK (balance_after >= 0),
    INDEX idx_history (cmnd, id),
    FOREIGN KEY (cmnd) REFERENCES accounts(cmnd)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
