-- Flyway migration V1: creates the complete schema. Flyway runs it once and records it, so schema
-- changes are versioned, repeatable and reviewable (never edit this file after it has been applied).

CREATE TABLE customers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  name VARCHAR(255) NOT NULL,
  email VARCHAR(255), phone VARCHAR(50), address VARCHAR(255),
  city VARCHAR(100), region VARCHAR(100), postal_code VARCHAR(20)
) ENGINE=InnoDB;

CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  full_name VARCHAR(255) NOT NULL,
  email VARCHAR(255) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  role VARCHAR(30) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  customer_id BIGINT NULL,
  reset_token VARCHAR(100), reset_token_expiry DATETIME(6), last_login_at DATETIME(6),
  CONSTRAINT fk_users_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
) ENGINE=InnoDB;
CREATE INDEX idx_users_role ON users(role);
CREATE INDEX idx_users_reset_token ON users(reset_token);

CREATE TABLE products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  name VARCHAR(255) NOT NULL, category VARCHAR(100) NOT NULL, brand VARCHAR(100), model VARCHAR(100)
) ENGINE=InnoDB;

CREATE TABLE warranties (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  product_id BIGINT NOT NULL, customer_id BIGINT NULL,
  serial_number VARCHAR(100) NOT NULL UNIQUE,
  purchase_date DATE, start_date DATE NOT NULL, end_date DATE NOT NULL,
  coverage_type VARCHAR(100), active BOOLEAN NOT NULL DEFAULT TRUE,
  CONSTRAINT fk_war_product FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT fk_war_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
) ENGINE=InnoDB;

CREATE TABLE claims (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  claim_number VARCHAR(40) NOT NULL UNIQUE,
  customer_id BIGINT NOT NULL, product_id BIGINT NULL, warranty_id BIGINT NULL,
  serial_number VARCHAR(100) NOT NULL,
  purchase_date DATE, damage_date DATE, claim_date DATE NOT NULL,
  failure_description VARCHAR(2000), damage_details VARCHAR(2000),
  claim_amount DECIMAL(14,2), service_center VARCHAR(255),
  status VARCHAR(30) NOT NULL,
  risk_score INT, risk_category VARCHAR(20),
  created_by BIGINT NULL, updated_at DATETIME(6),
  CONSTRAINT fk_claim_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
  CONSTRAINT fk_claim_product FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT fk_claim_warranty FOREIGN KEY (warranty_id) REFERENCES warranties(id),
  CONSTRAINT fk_claim_creator FOREIGN KEY (created_by) REFERENCES users(id)
) ENGINE=InnoDB;
-- Indexes on the columns used by duplicate detection, filtering and dashboards
CREATE INDEX idx_claims_serial ON claims(serial_number);
CREATE INDEX idx_claims_customer ON claims(customer_id);
CREATE INDEX idx_claims_status ON claims(status);
CREATE INDEX idx_claims_date ON claims(claim_date);
CREATE INDEX idx_claims_service_center ON claims(service_center);

CREATE TABLE claim_documents (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  claim_id BIGINT NOT NULL, doc_type VARCHAR(30) NOT NULL,
  original_filename VARCHAR(255), stored_path VARCHAR(500), content_type VARCHAR(100), size_bytes BIGINT NOT NULL DEFAULT 0,
  sha256 VARCHAR(64) NOT NULL,
  extracted_text LONGTEXT, extracted_invoice_number VARCHAR(255), extracted_invoice_date DATE, extracted_amount DECIMAL(14,2),
  image_hash VARCHAR(32), tamper_note VARCHAR(1000), ocr_status VARCHAR(20), verified BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT fk_doc_claim FOREIGN KEY (claim_id) REFERENCES claims(id)
) ENGINE=InnoDB;
CREATE INDEX idx_docs_claim ON claim_documents(claim_id);
CREATE INDEX idx_docs_sha ON claim_documents(sha256);
CREATE INDEX idx_docs_invoice ON claim_documents(extracted_invoice_number);

CREATE TABLE claim_analysis (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  claim_id BIGINT NOT NULL, risk_score INT NOT NULL, risk_category VARCHAR(20) NOT NULL, confidence INT,
  summary TEXT, recommendations TEXT, limitations TEXT,
  CONSTRAINT fk_an_claim FOREIGN KEY (claim_id) REFERENCES claims(id)
) ENGINE=InnoDB;
CREATE INDEX idx_an_claim ON claim_analysis(claim_id);

CREATE TABLE fraud_indicators (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  claim_id BIGINT NOT NULL, analysis_id BIGINT NULL,
  code VARCHAR(50) NOT NULL, title VARCHAR(255) NOT NULL, severity VARCHAR(10) NOT NULL, weight INT NOT NULL DEFAULT 0,
  evidence TEXT,
  CONSTRAINT fk_ind_claim FOREIGN KEY (claim_id) REFERENCES claims(id),
  CONSTRAINT fk_ind_analysis FOREIGN KEY (analysis_id) REFERENCES claim_analysis(id)
) ENGINE=InnoDB;
CREATE INDEX idx_ind_claim ON fraud_indicators(claim_id);
CREATE INDEX idx_ind_code ON fraud_indicators(code);

CREATE TABLE investigation_cases (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  case_number VARCHAR(40) NOT NULL UNIQUE,
  claim_id BIGINT NOT NULL, assigned_to BIGINT NULL, created_by BIGINT NULL,
  status VARCHAR(30) NOT NULL, priority VARCHAR(10), due_date DATE,
  findings TEXT, conclusion TEXT, closed_at DATETIME(6),
  CONSTRAINT fk_case_claim FOREIGN KEY (claim_id) REFERENCES claims(id),
  CONSTRAINT fk_case_assignee FOREIGN KEY (assigned_to) REFERENCES users(id),
  CONSTRAINT fk_case_creator FOREIGN KEY (created_by) REFERENCES users(id)
) ENGINE=InnoDB;
CREATE INDEX idx_case_claim ON investigation_cases(claim_id);
CREATE INDEX idx_case_status ON investigation_cases(status);

CREATE TABLE investigation_notes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  case_id BIGINT NOT NULL, author_id BIGINT NOT NULL, content TEXT NOT NULL,
  CONSTRAINT fk_note_case FOREIGN KEY (case_id) REFERENCES investigation_cases(id),
  CONSTRAINT fk_note_author FOREIGN KEY (author_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE investigation_evidence (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  case_id BIGINT NOT NULL, description VARCHAR(1000) NOT NULL, document_id BIGINT NULL, added_by BIGINT NULL,
  CONSTRAINT fk_ev_case FOREIGN KEY (case_id) REFERENCES investigation_cases(id),
  CONSTRAINT fk_ev_doc FOREIGN KEY (document_id) REFERENCES claim_documents(id),
  CONSTRAINT fk_ev_user FOREIGN KEY (added_by) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE claim_history (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  claim_id BIGINT NOT NULL, action VARCHAR(60) NOT NULL, detail VARCHAR(1000), actor VARCHAR(255),
  CONSTRAINT fk_hist_claim FOREIGN KEY (claim_id) REFERENCES claims(id)
) ENGINE=InnoDB;
CREATE INDEX idx_hist_claim ON claim_history(claim_id);

CREATE TABLE notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL, type VARCHAR(40) NOT NULL, message VARCHAR(500) NOT NULL, link VARCHAR(255),
  read_flag BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;
CREATE INDEX idx_notif_user ON notifications(user_id, read_flag);

CREATE TABLE audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  username VARCHAR(255), action VARCHAR(60) NOT NULL, entity_type VARCHAR(255), entity_id VARCHAR(255),
  detail VARCHAR(1000), ip_address VARCHAR(255)
) ENGINE=InnoDB;
CREATE INDEX idx_audit_created ON audit_logs(created_at);

CREATE TABLE agent_conversations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  claim_id BIGINT NULL, user_id BIGINT NOT NULL, title VARCHAR(255),
  CONSTRAINT fk_conv_claim FOREIGN KEY (claim_id) REFERENCES claims(id),
  CONSTRAINT fk_conv_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE agent_messages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  conversation_id BIGINT NOT NULL, role VARCHAR(10) NOT NULL, content TEXT NOT NULL,
  evidence_refs VARCHAR(1000), ai_generated BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT fk_msg_conv FOREIGN KEY (conversation_id) REFERENCES agent_conversations(id)
) ENGINE=InnoDB;

CREATE TABLE approvals (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  case_id BIGINT NOT NULL, manager_id BIGINT NOT NULL, decision VARCHAR(30) NOT NULL, comments VARCHAR(2000),
  CONSTRAINT fk_appr_case FOREIGN KEY (case_id) REFERENCES investigation_cases(id),
  CONSTRAINT fk_appr_mgr FOREIGN KEY (manager_id) REFERENCES users(id)
) ENGINE=InnoDB;
