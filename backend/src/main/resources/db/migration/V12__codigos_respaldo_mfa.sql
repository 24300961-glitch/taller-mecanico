ALTER TABLE users ADD COLUMN backup_code_mfa_enabled BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE auth_backup_codes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    codigo_hash VARCHAR(100) NOT NULL,
    usado_en TIMESTAMP NULL,
    CONSTRAINT fk_backup_codes_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_backup_codes_user_used (user_id, usado_en)
);
