package mx.tallermecanico.app.ordenes;

import jakarta.persistence.*;
import mx.tallermecanico.app.auth.UserAccount;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

/** Bitácora de la asignación inicial y de cada reasignación del responsable técnico. */
@Entity
@Table(name = "orden_asignaciones", indexes = @Index(name = "idx_asignaciones_orden", columnList = "orden_id"))
@EntityListeners(AuditingEntityListener.class)
public class OrdenAsignacion {

    /** Distingue la asignación inicial de una reasignación posterior. */
    public enum Tipo { ASIGNACION, REASIGNACION }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false)
    private OrdenReparacion orden;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "tecnico_id", nullable = false)
    private UserAccount tecnico;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "tecnico_anterior_id")
    private UserAccount tecnicoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Tipo tipo;

    @Column(length = 500)
    private String motivo;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(length = 190, updatable = false)
    private String createdBy;

    protected OrdenAsignacion() {}

    /** Registra un movimiento de asignación.
     * @param orden orden afectada
     * @param tecnico técnico asignado
     * @param tecnicoAnterior técnico previo; null en la asignación inicial
     * @param tipo asignación o reasignación
     * @param motivo motivo de la reasignación; puede ser null
     */
    public OrdenAsignacion(OrdenReparacion orden, UserAccount tecnico, UserAccount tecnicoAnterior,
                           Tipo tipo, String motivo) {
        this.orden = orden;
        this.tecnico = tecnico;
        this.tecnicoAnterior = tecnicoAnterior;
        this.tipo = tipo;
        this.motivo = motivo;
    }

    public Long getId() { return id; }
    public OrdenReparacion getOrden() { return orden; }
    public UserAccount getTecnico() { return tecnico; }
    public UserAccount getTecnicoAnterior() { return tecnicoAnterior; }
    public Tipo getTipo() { return tipo; }
    public String getMotivo() { return motivo; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
}
