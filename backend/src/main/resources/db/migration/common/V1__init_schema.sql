CREATE TABLE departments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(64) NOT NULL,
    manager_id BIGINT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_departments_code UNIQUE (code)
);

CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(64) NOT NULL,
    email VARCHAR(128) NULL,
    department_id BIGINT NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments (id)
);

CREATE TABLE roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(64) NOT NULL,
    description VARCHAR(255) NULL,
    CONSTRAINT uk_roles_code UNIQUE (code)
);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id)
);

CREATE TABLE approval_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    department_id BIGINT NULL,
    min_amount DECIMAL(18, 2) NOT NULL,
    max_amount DECIMAL(18, 2) NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    version INT NOT NULL DEFAULT 1,
    created_by BIGINT NULL,
    updated_by BIGINT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT fk_rule_department FOREIGN KEY (department_id) REFERENCES departments (id)
);

CREATE TABLE approval_rule_node (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_id BIGINT NOT NULL,
    node_order INT NOT NULL,
    node_name VARCHAR(64) NOT NULL,
    approver_role VARCHAR(32) NOT NULL,
    CONSTRAINT uk_rule_node UNIQUE (rule_id, node_order),
    CONSTRAINT fk_rule_node_rule FOREIGN KEY (rule_id) REFERENCES approval_rule (id) ON DELETE CASCADE
);

CREATE TABLE purchase_request (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_no VARCHAR(32) NOT NULL,
    title VARCHAR(128) NOT NULL,
    purpose VARCHAR(1000) NOT NULL DEFAULT '',
    department_id BIGINT NOT NULL,
    applicant_id BIGINT NOT NULL,
    total_amount DECIMAL(18, 2) NOT NULL DEFAULT 0,
    currency VARCHAR(8) NOT NULL DEFAULT 'CNY',
    status VARCHAR(32) NOT NULL,
    current_node_order INT NULL,
    rule_id BIGINT NULL,
    rule_version INT NULL,
    rule_snapshot TEXT NULL,
    submission_round INT NOT NULL DEFAULT 0,
    version INT NOT NULL DEFAULT 0,
    payee_name VARCHAR(128) NOT NULL DEFAULT '',
    payee_bank VARCHAR(128) NOT NULL DEFAULT '',
    payee_account VARCHAR(64) NOT NULL DEFAULT '',
    submitted_at DATETIME NULL,
    approved_at DATETIME NULL,
    paid_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_request_no UNIQUE (request_no),
    CONSTRAINT fk_request_department FOREIGN KEY (department_id) REFERENCES departments (id),
    CONSTRAINT fk_request_applicant FOREIGN KEY (applicant_id) REFERENCES users (id)
);

CREATE TABLE purchase_request_item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    line_no INT NOT NULL,
    item_name VARCHAR(128) NOT NULL,
    specification VARCHAR(255) NOT NULL DEFAULT '',
    unit VARCHAR(32) NOT NULL DEFAULT '件',
    quantity DECIMAL(18, 3) NOT NULL,
    unit_price DECIMAL(18, 2) NOT NULL,
    subtotal DECIMAL(18, 2) NOT NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_item_request FOREIGN KEY (request_id) REFERENCES purchase_request (id) ON DELETE CASCADE
);

CREATE TABLE approval_task (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    round_no INT NOT NULL,
    node_order INT NOT NULL,
    node_name VARCHAR(64) NOT NULL,
    required_role VARCHAR(32) NOT NULL,
    assignee_id BIGINT NULL,
    status VARCHAR(24) NOT NULL,
    comment VARCHAR(1000) NULL,
    acted_by BIGINT NULL,
    acted_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_task_node UNIQUE (request_id, round_no, node_order),
    CONSTRAINT fk_task_request FOREIGN KEY (request_id) REFERENCES purchase_request (id) ON DELETE CASCADE
);

CREATE TABLE approval_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    round_no INT NOT NULL,
    node_order INT NOT NULL,
    node_name VARCHAR(64) NOT NULL,
    actor_id BIGINT NOT NULL,
    actor_name VARCHAR(64) NOT NULL,
    actor_role VARCHAR(32) NOT NULL,
    action VARCHAR(24) NOT NULL,
    comment VARCHAR(1000) NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_approval_record_request FOREIGN KEY (request_id) REFERENCES purchase_request (id) ON DELETE CASCADE
);

CREATE TABLE payment_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_no VARCHAR(32) NOT NULL,
    request_id BIGINT NOT NULL,
    amount DECIMAL(18, 2) NOT NULL,
    payee_name VARCHAR(128) NOT NULL,
    payee_bank VARCHAR(128) NOT NULL,
    payee_account VARCHAR(64) NOT NULL,
    status VARCHAR(24) NOT NULL,
    attempt_no INT NOT NULL DEFAULT 1,
    max_attempts INT NOT NULL DEFAULT 3,
    failure_code VARCHAR(64) NULL,
    failure_reason VARCHAR(255) NULL,
    last_error VARCHAR(500) NULL,
    last_checked_at DATETIME NULL,
    initiated_by BIGINT NOT NULL,
    completed_at DATETIME NULL,
    version INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_payment_no UNIQUE (payment_no),
    CONSTRAINT uk_payment_request UNIQUE (request_id),
    CONSTRAINT fk_payment_request FOREIGN KEY (request_id) REFERENCES purchase_request (id)
);

CREATE TABLE payment_callback_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id VARCHAR(128) NULL,
    payment_no VARCHAR(32) NULL,
    raw_payload TEXT NULL,
    signature_valid TINYINT NOT NULL,
    process_status VARCHAR(32) NOT NULL,
    result_message VARCHAR(500) NULL,
    origin VARCHAR(24) NOT NULL,
    trace_id VARCHAR(64) NULL,
    received_at DATETIME NOT NULL,
    processed_at DATETIME NULL
);

CREATE TABLE payment_processed_event (
    event_id VARCHAR(128) PRIMARY KEY,
    payment_no VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    processed_at DATETIME NOT NULL
);

CREATE TABLE audit_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NULL,
    entity_type VARCHAR(32) NOT NULL,
    entity_id BIGINT NULL,
    action VARCHAR(48) NOT NULL,
    actor_id BIGINT NULL,
    actor_name VARCHAR(64) NOT NULL,
    actor_role VARCHAR(128) NULL,
    detail TEXT NULL,
    trace_id VARCHAR(64) NULL,
    created_at DATETIME NOT NULL
);

CREATE INDEX idx_users_department ON users (department_id);
CREATE INDEX idx_rule_enabled_department ON approval_rule (enabled, department_id);
CREATE INDEX idx_request_status ON purchase_request (status);
CREATE INDEX idx_request_applicant ON purchase_request (applicant_id);
CREATE INDEX idx_request_department ON purchase_request (department_id);
CREATE INDEX idx_request_created ON purchase_request (created_at);
CREATE INDEX idx_item_request ON purchase_request_item (request_id);
CREATE INDEX idx_task_request ON approval_task (request_id);
CREATE INDEX idx_task_assignee_status ON approval_task (assignee_id, status);
CREATE INDEX idx_task_role_status ON approval_task (required_role, status);
CREATE INDEX idx_record_request ON approval_record (request_id);
CREATE INDEX idx_payment_status ON payment_order (status, updated_at);
CREATE INDEX idx_callback_payment ON payment_callback_log (payment_no);
CREATE INDEX idx_callback_received ON payment_callback_log (received_at);
CREATE INDEX idx_audit_request ON audit_log (request_id, created_at);
CREATE INDEX idx_audit_action ON audit_log (action);
CREATE INDEX idx_audit_created ON audit_log (created_at);
