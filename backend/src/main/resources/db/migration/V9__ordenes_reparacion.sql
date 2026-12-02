-- Módulo de Órdenes de Reparación (Órdenes de Trabajo).
-- Script idempotente y seguro para MySQL 8: puede re-ejecutarse sin efectos secundarios
-- (CREATE TABLE IF NOT EXISTS), lo que protege el despliegue continuo ante reintentos.
-- La cancelación NO elimina registros: se conservan folio, evidencia, firmas e historial;
-- solo se libera el bloqueo diario al excluir del cómputo las órdenes canceladas.
-- Relaciones nullable permiten órdenes con taller/técnico aún no asignado.

CREATE TABLE IF NOT EXISTS ordenes_reparacion (
    id BIGINT NOT NULL AUTO_INCREMENT,
    folio VARCHAR(20) NOT NULL,
    cliente_id BIGINT NOT NULL,
    vehiculo_id BIGINT NOT NULL,
    taller_id BIGINT NOT NULL,
    asesor_id BIGINT NULL,
    tecnico_id BIGINT NULL,
    estado VARCHAR(30) NOT NULL,
    fecha_entrada DATETIME(6) NOT NULL,
    fecha_salida_estimada DATETIME(6) NULL,
    fecha_salida_real DATETIME(6) NULL,
    kilometraje INT NULL,
    nivel_combustible VARCHAR(20) NULL,
    sintomas VARCHAR(1000) NULL,
    recepcion_completa BIT(1) NOT NULL,
    dictamen VARCHAR(2000) NULL,
    mano_obra DECIMAL(12,2) NULL,
    subtotal DECIMAL(12,2) NULL,
    iva DECIMAL(12,2) NULL,
    total DECIMAL(12,2) NULL,
    -- Firma del cliente: nombre impreso, imagen (canvas/escaneada) y sello de tiempo exacto.
    firma_cliente VARCHAR(500) NULL,
    firma_cliente_imagen VARCHAR(500) NULL,
    firma_cliente_en DATETIME(6) NULL,
    -- Firma del representante del taller/negocio: nombre, imagen y sello de tiempo exacto.
    firma_taller VARCHAR(500) NULL,
    firma_taller_imagen VARCHAR(500) NULL,
    firma_taller_en DATETIME(6) NULL,
    pdf_path VARCHAR(500) NULL,
    finalizada_en DATETIME(6) NULL,
    cancelada_en DATETIME(6) NULL,
    cancelada_por VARCHAR(190) NULL,
    motivo_cancelacion VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(190),
    updated_at DATETIME(6),
    updated_by VARCHAR(190),
    PRIMARY KEY (id),
    CONSTRAINT uk_ordenes_folio UNIQUE (folio),
    CONSTRAINT fk_ordenes_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id),
    CONSTRAINT fk_ordenes_vehiculo FOREIGN KEY (vehiculo_id) REFERENCES vehiculos (id),
    CONSTRAINT fk_ordenes_taller FOREIGN KEY (taller_id) REFERENCES talleres (id),
    CONSTRAINT fk_ordenes_asesor FOREIGN KEY (asesor_id) REFERENCES users (id),
    CONSTRAINT fk_ordenes_tecnico FOREIGN KEY (tecnico_id) REFERENCES users (id),
    INDEX idx_ordenes_estado (estado),
    INDEX idx_ordenes_cliente (cliente_id),
    INDEX idx_ordenes_vehiculo (vehiculo_id),
    INDEX idx_ordenes_tecnico (tecnico_id),
    INDEX idx_ordenes_fecha (fecha_entrada),
    -- Apoya la restricción de ingreso diario (cliente + vehículo + estado + fecha).
    INDEX idx_ordenes_bloqueo (cliente_id, vehiculo_id, estado, fecha_entrada)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Desglose dinámico de refacciones registrado en el dictamen técnico.
CREATE TABLE IF NOT EXISTS orden_refacciones (
    id BIGINT NOT NULL AUTO_INCREMENT,
    orden_id BIGINT NOT NULL,
    cantidad INT NOT NULL,
    descripcion VARCHAR(250) NOT NULL,
    precio_unitario DECIMAL(12,2) NOT NULL,
    importe DECIMAL(12,2) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(190),
    PRIMARY KEY (id),
    CONSTRAINT fk_refacciones_orden FOREIGN KEY (orden_id) REFERENCES ordenes_reparacion (id),
    INDEX idx_refacciones_orden (orden_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Evidencia fotográfica de ingreso y de diagnóstico (archivos fuera de MySQL).
CREATE TABLE IF NOT EXISTS orden_evidencias (
    id BIGINT NOT NULL AUTO_INCREMENT,
    orden_id BIGINT NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    ruta VARCHAR(500) NOT NULL,
    nombre_original VARCHAR(255) NULL,
    content_type VARCHAR(100) NULL,
    tamano_bytes BIGINT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(190),
    PRIMARY KEY (id),
    CONSTRAINT fk_evidencias_orden FOREIGN KEY (orden_id) REFERENCES ordenes_reparacion (id),
    INDEX idx_evidencias_orden (orden_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Bitácora de asignaciones y reasignaciones del responsable técnico, con motivo.
CREATE TABLE IF NOT EXISTS orden_asignaciones (
    id BIGINT NOT NULL AUTO_INCREMENT,
    orden_id BIGINT NOT NULL,
    tecnico_id BIGINT NOT NULL,
    tecnico_anterior_id BIGINT NULL,
    tipo VARCHAR(20) NOT NULL,
    motivo VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(190),
    PRIMARY KEY (id),
    CONSTRAINT fk_asignaciones_orden FOREIGN KEY (orden_id) REFERENCES ordenes_reparacion (id),
    CONSTRAINT fk_asignaciones_tecnico FOREIGN KEY (tecnico_id) REFERENCES users (id),
    INDEX idx_asignaciones_orden (orden_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Trazabilidad funcional: creación, evidencia, asignaciones, cambios de estado, dictamen, firmas, cierre y cancelación.
CREATE TABLE IF NOT EXISTS orden_bitacora (
    id BIGINT NOT NULL AUTO_INCREMENT,
    orden_id BIGINT NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    estado_anterior VARCHAR(30) NULL,
    estado_nuevo VARCHAR(30) NULL,
    detalle VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(190),
    PRIMARY KEY (id),
    CONSTRAINT fk_bitacora_orden FOREIGN KEY (orden_id) REFERENCES ordenes_reparacion (id),
    INDEX idx_bitacora_orden (orden_id),
    INDEX idx_bitacora_fecha (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
