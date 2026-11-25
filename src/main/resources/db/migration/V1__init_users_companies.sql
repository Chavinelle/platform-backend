CREATE TABLE roles (
    id   SMALLSERIAL PRIMARY KEY,
    name VARCHAR(30) NOT NULL UNIQUE
);

INSERT INTO roles (name) VALUES
  ('CANDIDAT'), ('RECRUTEUR'), ('MANAGER'),
  ('ADMIN_ENTREPRISE'), ('SUPER_ADMIN');

CREATE TABLE companies (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(150) NOT NULL,
    sector        VARCHAR(100),
    size          VARCHAR(50),
    country       VARCHAR(100),
    website       VARCHAR(255),
    logo_path     VARCHAR(255),
    description   TEXT,
    status        VARCHAR(20) NOT NULL DEFAULT 'EN_ATTENTE',  -- EN_ATTENTE, VALIDEE, REFUSEE, SUSPENDUE
    created_at    TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE users (
    id                    BIGSERIAL PRIMARY KEY,
    email                 VARCHAR(255) NOT NULL UNIQUE,
    password_hash         VARCHAR(255) NOT NULL,
    role_id               SMALLINT NOT NULL REFERENCES roles(id),
    company_id            BIGINT REFERENCES companies(id),
    status                VARCHAR(20) NOT NULL DEFAULT 'ACTIF',  -- ACTIF, DESACTIVE, SUSPENDU
    email_verified        BOOLEAN NOT NULL DEFAULT FALSE,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until          TIMESTAMP,
    created_at            TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_company ON users(company_id);

CREATE TABLE candidate_profiles (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    first_name  VARCHAR(100) NOT NULL,
    last_name   VARCHAR(100) NOT NULL,
    phone       VARCHAR(30),
    city        VARCHAR(100),
    country     VARCHAR(100),
    summary     TEXT,
    photo_path  VARCHAR(255),
    visibility  VARCHAR(30) NOT NULL DEFAULT 'PRIVE',   -- PRIVE, ENTREPRISES_POSTULEES, PUBLIC
    created_at  TIMESTAMP NOT NULL DEFAULT NOW()
);