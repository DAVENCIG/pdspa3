-- Run this once in phpMyAdmin (or the mysql CLI) to create the database
-- that replaces users.txt, super_admin_code.txt, registration_recovery.txt,
-- login_log.txt, appointments.txt, calendar_activities.txt and
-- marriage_records.txt.

CREATE DATABASE IF NOT EXISTS paspa_db
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE paspa_db;

-- Replaces users.txt  (email|password|role)
CREATE TABLE IF NOT EXISTS users (
    email    VARCHAR(150) PRIMARY KEY,           -- the username
    password VARCHAR(255) NOT NULL,
    role     VARCHAR(50)  NOT NULL,              -- SUPER_ADMIN / ADMIN / STAFF
    -- Staff Accounts (the app also adds these automatically if missing).
    -- Accounts are never deleted; status 'Inactive' blocks sign-in.
    employee_id          VARCHAR(30),            -- PDSPA-EMP-001
    full_name            VARCHAR(150),
    position             VARCHAR(100),
    status               VARCHAR(20) DEFAULT 'Active',
    must_change_password VARCHAR(1)  DEFAULT '0' -- '1' after Create Account (temporary password)
);

-- Replaces super_admin_code.txt and registration_recovery.txt
-- (simple key/value settings table)
CREATE TABLE IF NOT EXISTS app_settings (
    setting_key   VARCHAR(50) PRIMARY KEY,
    setting_value VARCHAR(255)
);

-- Replaces login_log.txt
CREATE TABLE IF NOT EXISTS login_log (
    id        INT AUTO_INCREMENT PRIMARY KEY,
    logged_at DATETIME NOT NULL,
    email     VARCHAR(150) NOT NULL
);

-- Replaces appointments.txt
-- Columns follow the exact left-to-right order used in the .txt file,
-- so record[0] -> reference_id, record[1] -> full_name, etc.
CREATE TABLE IF NOT EXISTS appointments (
    reference_id   VARCHAR(20) PRIMARY KEY,
    full_name      VARCHAR(150),
    sacrament_type VARCHAR(100),
    detail_4       VARCHAR(255),
    scheduled_date VARCHAR(20),
    status         VARCHAR(30),
    detail_7       VARCHAR(255),
    contact_number VARCHAR(50),
    detail_9       VARCHAR(255),
    notes          VARCHAR(255),
    created_at     VARCHAR(30),
    detail_12      VARCHAR(150),
    sort_order     INT AUTO_INCREMENT UNIQUE,
    -- Request flow (the app also adds these automatically if missing)
    preferred_schedule VARCHAR(40),
    approved_time      VARCHAR(20),
    receipt_date       VARCHAR(20),
    verified_by        VARCHAR(150),
    status_reason      VARCHAR(255)
);

-- Replaces calendar_activities.txt (date|type|description)
CREATE TABLE IF NOT EXISTS calendar_activities (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    activity_date  VARCHAR(20),
    activity_type  VARCHAR(50),
    description    VARCHAR(255),
    -- Calendar of Activities (the app also adds these automatically if missing)
    status         VARCHAR(20) DEFAULT 'Active',
    start_time     VARCHAR(20),
    end_time       VARCHAR(20),
    all_day        VARCHAR(1) DEFAULT '0',
    blocking       VARCHAR(1) DEFAULT '0',
    location       VARCHAR(255),
    priests        VARCHAR(500),
    notes          TEXT
);

-- Book Entity: digital index of the parish registers (the app also creates this automatically).
-- Entries are never deleted; corrections set status = 'Corrected' and add a line to corrections.
CREATE TABLE IF NOT EXISTS book_entries (
    entry_id       VARCHAR(20) PRIMARY KEY,   -- BK-0001
    book_type      VARCHAR(60),               -- Baptismal Register, Confirmation Register, ...
    sacrament_type VARCHAR(60),
    book_no        VARCHAR(20),
    page_no        VARCHAR(20),
    entry_no       VARCHAR(20),
    recipient      VARCHAR(200),
    officiant      VARCHAR(200),
    sacrament_date VARCHAR(20),               -- YYYY-MM-DD
    arrival_date   VARCHAR(20),
    linked_request VARCHAR(20),               -- appointments.reference_id, or empty
    encoded_by     VARCHAR(150),
    encoded_at     VARCHAR(20),
    remarks        TEXT,
    status         VARCHAR(20) DEFAULT 'Active',
    corrections    TEXT
);

-- Certificates (the app also creates these automatically).
-- One row per certificate number; reprints keep the same number and increase reprints.
CREATE TABLE IF NOT EXISTS certificates (
    cert_no     VARCHAR(30) PRIMARY KEY,      -- PdSPA-BAP-2026-0001
    request_ref VARCHAR(20),                  -- appointments.reference_id
    cert_type   VARCHAR(40),                  -- Baptism / Confirmation / Marriage / Death Certificate
    subject     VARCHAR(200),
    issued_by   VARCHAR(150),
    issued_at   VARCHAR(20),                  -- YYYY-MM-DD HH:mm
    status      VARCHAR(20) DEFAULT 'Issued',
    reprints    INT DEFAULT 0,
    issuance_id VARCHAR(20)                   -- CI-0001 (Certificate Issuance)
);

-- Every issue and reprint, with the reason (feeds Certificate Issuance).
CREATE TABLE IF NOT EXISTS certificate_log (
    id       INT AUTO_INCREMENT PRIMARY KEY,
    cert_no  VARCHAR(30),
    action   VARCHAR(20),                     -- Issued / Reprinted / Voided
    reason   VARCHAR(255),
    done_by  VARCHAR(150),
    done_at  VARCHAR(20)
);

-- Replaces marriage_records.txt (append-only draft log)
CREATE TABLE IF NOT EXISTS marriage_records (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    saved_at         VARCHAR(30),
    fields_data      TEXT,
    groom_affidavit  TEXT,
    bride_affidavit  TEXT
);

-- Service Configuration: editable fees, printing, availability and calendar rules.
CREATE TABLE IF NOT EXISTS service_configs (
    service_key          VARCHAR(60) PRIMARY KEY,
    service_name         VARCHAR(120) NOT NULL,
    base_fee             DECIMAL(10,2) NOT NULL DEFAULT 0,
    description          TEXT,
    requires_printing    TINYINT(1) DEFAULT 0,
    active               TINYINT(1) DEFAULT 1,
    schedulable          TINYINT(1) DEFAULT 0,
    requires_appointment TINYINT(1) DEFAULT 0,
    duration_minutes     INT DEFAULT 15,
    calendar_category    VARCHAR(60),
    sort_order           INT DEFAULT 0
);

-- Read-only Activity Logs / Audit Logs screen.
CREATE TABLE IF NOT EXISTS audit_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    logged_at   DATETIME NOT NULL,
    actor       VARCHAR(150),
    action      VARCHAR(80),
    module      VARCHAR(80),
    client_name VARCHAR(200),
    record_id   VARCHAR(100),
    details     TEXT,
    INDEX idx_audit_at (logged_at),
    INDEX idx_audit_module (module)
);

-- Restore from Backup records a request for administrator follow-up.
-- It does not restore or overwrite database contents automatically.
CREATE TABLE IF NOT EXISTS backup_requests (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    backup_file  VARCHAR(1000) NOT NULL,
    reason       TEXT NOT NULL,
    requested_by VARCHAR(150),
    requested_at DATETIME NOT NULL
);

-- ---------------------------------------------------------------
-- Seed data copied from the old .txt files, plus the default service list,
-- so the app is ready to use the first time it runs against MySQL.
-- ---------------------------------------------------------------

INSERT INTO users (email, password, role) VALUES
    ('Armand', '12345', 'SUPER_ADMIN')
ON DUPLICATE KEY UPDATE password = VALUES(password), role = VALUES(role);

INSERT INTO app_settings (setting_key, setting_value) VALUES
    ('super_admin_code', '123')
ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value);

INSERT IGNORE INTO service_configs
    (service_key, service_name, base_fee, description, requires_printing, active,
     schedulable, requires_appointment, duration_minutes, calendar_category, sort_order)
VALUES
    ('Baptism', 'Baptism', 300.00, 'Infant/child baptism and Baptismal Certificate', 1, 1, 1, 1, 60, 'Holy Mass', 0),
    ('Confirmation', 'Confirmation', 150.00, 'Confirmation document service', 1, 1, 0, 0, 15, '', 1),
    ('First Holy Communion', 'First Holy Communion', 100.00, 'First Holy Communion document service', 1, 1, 0, 0, 15, '', 2),
    ('Marriage', 'Marriage', 3500.00, 'Marriage and Wedding Mass', 1, 1, 1, 1, 90, 'Wedding Mass', 3),
    ('Funeral Mass', 'Funeral Mass', 1000.00, 'Funeral Mass', 0, 1, 1, 1, 60, 'Funeral Mass', 4),
    ('Death Certificate', 'Death Certificate', 150.00, 'Parish Death Certificate from the Register of Dead', 1, 1, 0, 0, 15, '', 5),
    ('No Record', 'No Record', 100.00, 'No Record certification', 0, 1, 0, 0, 15, '', 6),
    ('Good Standing Membership', 'Good Standing/Membership', 100.00, 'Good Standing certification — awaiting parish-approved layout', 0, 1, 0, 0, 15, '', 7);

INSERT INTO calendar_activities (activity_date, activity_type, description) VALUES
    ('2026-10-03', 'Meeting', '000'),
    ('2026-10-03', 'Liturgical', '999');

INSERT INTO appointments
    (reference_id, full_name, sacrament_type, detail_4, scheduled_date, status,
     detail_7, contact_number, detail_9, notes, created_at, detail_12)
VALUES
    ('REF-010','fdsfhsfgh','Baptismal','dfghfgh','2026-09-30','Scheduled','dfghdfhfg','4563456','ghfdghfdgh','Scheduled for 2026-09-30.','2026-09-26 20:42','dfghfgh'),
    ('REF-009','fgjghjg','First Holy Communion','fgfgkghj','2026-09-30','Scheduled','jghjfghjg','56745745','mfghmcbmmbn','Scheduled for 2026-09-30.','2026-09-26 19:24','fghjgfhj'),
    ('REF-008','dsfhdh','Confirmation','dfgfdhgh','2026-10-02','Scheduled','ghdfghfdgh','76456756','gfhjgfhj','Scheduled for October 2, 2026 at 8:00 AM.','2026-09-26 19:21','fhdfghfhfdg'),
    ('REF-007','sdfhghfdg','Good Standing/Membership','fgkgfhkfghk','2026-10-01','Scheduled','jgjgjgfjgh','468465','gfghkgkfghkgk','Scheduled for 2026-10-01.','2026-09-26 19:16','gfhjghj'),
    ('REF-006','dfjghj','Baptismal','fhjkfhjkhf','','Pending','jkfhfjhkfhj','567957897','98769jkfhjkf','','2026-09-26 18:51','fhjkfhjkfh'),
    ('REF-005','sfghfdghdfghdf','First Holy Communion','ghjfghjfghj','2026-09-26','Completed','gfhjgfhjgfjfghj','567456756','jghjdghj','Appointment completed.','2026-09-26 18:50','fghjgfhjghjghj'),
    ('REF-004','dhjdgh','Matrimony','ghfjfghjfghjgf','2026-09-27','Scheduled','fghjfghjfghj','45645685','jhjghjfgj','Scheduled for 2026-09-27.','2026-09-26 18:44','hjghjgfhjgfhj'),
    ('REF-003','fjkfhjkfh','Baptismal','kfhjkhjkfh','2026-09-28','Scheduled','dfgjdfgjgfj','95895979','ykhjkfhjkfh','Scheduled for 2026-09-28.','2026-09-26 18:42','dfgdfgjfj'),
    ('REF-002','ghkghk','Baptismal','fhjkfhjk','2026-09-29','Scheduled','fhjkfhjkjkfh','768567','fkhjk','Scheduled for 2026-09-29.','2026-09-26 18:41','fhjkfhjk'),
    ('REF-001','dfgjdghk','Baptismal','fghjghjf','2026-09-30','Scheduled','fghjfghjf','4678647','fghkfhk','Scheduled for 2026-09-30.','2026-09-26 18:36','fghjfgh')
ON DUPLICATE KEY UPDATE status = VALUES(status);
