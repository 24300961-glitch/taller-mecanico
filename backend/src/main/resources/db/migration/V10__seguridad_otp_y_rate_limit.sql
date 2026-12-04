-- Módulo de seguridad: control de acceso sin contraseña (OTP) y rate limiting.
-- Script idempotente para MySQL 8.

-- Tabla de intentos de acceso para control de rate limiting (máximo 5 intentos fallidos).
CREATE TABLE IF NOT EXISTS intentos_acceso (
    id BIGINT NOT NULL AUTO_INCREMENT,
    identificador VARCHAR(255) NOT NULL COMMENT 'Correo electrónico o IP del solicitante',
    tipo VARCHAR(20) NOT NULL COMMENT 'EMAIL o IP',
    intentos_fallidos INT NOT NULL DEFAULT 0,
    bloqueado_hasta DATETIME(6) NULL COMMENT 'Momento hasta el cual está bloqueado el acceso',
    ultimo_intento DATETIME(6) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    actualizado_en DATETIME(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_intentos_identificador_tipo (identificador, tipo),
    INDEX idx_intentos_bloqueado (tipo, bloqueado_hasta),
    INDEX idx_intentos_ultimo (tipo, ultimo_intento)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Tabla de códigos de acceso de un solo uso (OTP) para login sin contraseña.
CREATE TABLE IF NOT EXISTS codigos_acceso (
    id BIGINT NOT NULL AUTO_INCREMENT,
    correo VARCHAR(190) NOT NULL,
    codigo_hash VARCHAR(128) NOT NULL COMMENT 'SHA-256 del código de un solo uso',
    expira_en DATETIME(6) NOT NULL,
    usado_en DATETIME(6) NULL,
    creado_en DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_codigos_correo_activo (correo, usado_en),
    INDEX idx_codigos_expira (expira_en),
    INDEX idx_codigos_correo (correo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Campo de nombre del administrador en las órdenes de reparación (para firma física en PDF).
ALTER TABLE ordenes_reparacion
    ADD COLUMN IF NOT EXISTS nombre_administrador VARCHAR(500) NULL
    AFTER firma_taller_imagen;
