package mx.tallermecanico.app.ordenes;

import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

/** Evento de trazabilidad de una orden, ordenado cronológicamente. */
@Entity
@Table(name = "orden_bitacora", indexes = {
        @Index(name = "idx_bitacora_orden", columnList = "orden_id"),
        @Index(name = "idx_bitacora_fecha", columnList = "created_at")
})
@EntityListeners(AuditingEntityListener.class)
public class OrdenBitacora {

    /** Tipos de evento registrados para trazabilidad. */
    public enum Tipo {
        CREACION, EVIDENCIA, ASIGNACION, REASIGNACION, ESTADO, DICTAMEN, CIERRE, CANCELACION
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false)
    private OrdenReparacion orden;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Tipo tipo;

    @Column(length = 30)
    private String estadoAnterior;

    @Column(length = 30)
    private String estadoNuevo;

    @Column(length = 500)
    private String detalle;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(length = 190, updatable = false)
    private String createdBy;

    protected OrdenBitacora() {}

    /** Registra un evento de la orden.
     * @param orden orden afectada
     * @param tipo tipo de evento
     * @param estadoAnterior estado previo; puede ser null
     * @param estadoNuevo estado resultante; puede ser null
     * @param detalle descripción breve; puede ser null
     */
    public OrdenBitacora(OrdenReparacion orden, Tipo tipo, String estadoAnterior, String estadoNuevo, String detalle) {
        this.orden = orden;
        this.tipo = tipo;
        this.estadoAnterior = estadoAnterior;
        this.estadoNuevo = estadoNuevo;
        this.detalle = detalle != null && detalle.length() > 500 ? detalle.substring(0, 500) : detalle;
    }

    public Long getId() { return id; }
    public OrdenReparacion getOrden() { return orden; }
    public Tipo getTipo() { return tipo; }
    public String getEstadoAnterior() { return estadoAnterior; }
    public String getEstadoNuevo() { return estadoNuevo; }
    public String getDetalle() { return detalle; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
}
