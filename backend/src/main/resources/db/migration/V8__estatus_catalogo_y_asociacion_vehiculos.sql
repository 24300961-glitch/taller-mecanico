-- Catálogo global de estatus y desvinculación de vehículos.
-- Todo aditivo: no elimina datos ni renombra columnas existentes.

-- 1) Catálogo de estatus de taller (ACTIVO / BAJA).
CREATE TABLE catalogo_estatus (
    id BIGINT NOT NULL AUTO_INCREMENT,
    clave VARCHAR(20) NOT NULL,
    nombre VARCHAR(60) NOT NULL,
    descripcion VARCHAR(160) NULL,
    orden INT NOT NULL,
    activo BIT(1) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_catalogo_estatus_clave UNIQUE (clave)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO catalogo_estatus (clave, nombre, descripcion, orden, activo) VALUES
    ('ACTIVO', 'Activo', 'Taller disponible para recibir vehículos y asociaciones.', 1, 1),
    ('BAJA', 'Baja', 'Taller inactivo; conserva su historial pero no admite nuevas asociaciones.', 2, 1)
ON DUPLICATE KEY UPDATE nombre = VALUES(nombre), descripcion = VALUES(descripcion),
    orden = VALUES(orden), activo = VALUES(activo);

-- 2) Índice para validar correos duplicados de talleres sin bloquear datos históricos.
SET @idx_email = (SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'talleres' AND index_name = 'idx_talleres_email');
SET @sql_email = IF(@idx_email = 0,
    'CREATE INDEX idx_talleres_email ON talleres (email)',
    'SELECT 1');
PREPARE stmt FROM @sql_email;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3) Un vehículo puede quedar sin propietario al desvincularlo.
SET @fk_cliente = (SELECT CONSTRAINT_NAME
    FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'vehiculos'
      AND COLUMN_NAME = 'cliente_id'
      AND REFERENCED_TABLE_NAME = 'clientes'
    LIMIT 1);
SET @sql_drop_fk = IF(@fk_cliente IS NULL, 'SELECT 1',
    CONCAT('ALTER TABLE vehiculos DROP FOREIGN KEY `', @fk_cliente, '`'));
PREPARE stmt FROM @sql_drop_fk;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET FOREIGN_KEY_CHECKS = 0;
ALTER TABLE vehiculos MODIFY COLUMN cliente_id BIGINT NULL;
SET FOREIGN_KEY_CHECKS = 1;

SET @fk_cliente_restante = (SELECT COUNT(*)
    FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'vehiculos'
      AND COLUMN_NAME = 'cliente_id'
      AND REFERENCED_TABLE_NAME = 'clientes');
SET @sql_add_fk = IF(@fk_cliente_restante = 0,
    'ALTER TABLE vehiculos ADD CONSTRAINT fk_vehiculos_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id)',
    'SELECT 1');
PREPARE stmt FROM @sql_add_fk;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
