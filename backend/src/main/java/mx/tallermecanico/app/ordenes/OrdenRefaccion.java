package mx.tallermecanico.app.ordenes;

import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;

/** Renglón de refacción del dictamen técnico. */
@Entity
@Table(name = "orden_refacciones", indexes = @Index(name = "idx_refacciones_orden", columnList = "orden_id"))
@EntityListeners(AuditingEntityListener.class)
public class OrdenRefaccion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false)
    private OrdenReparacion orden;

    @Column(nullable = false)
    private int cantidad;

    @Column(nullable = false, length = 250)
    private String descripcion;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal importe;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(length = 190, updatable = false)
    private String createdBy;

    protected OrdenRefaccion() {}

    /** Crea un renglón de refacción.
     * @param orden orden a la que pertenece
     * @param cantidad piezas solicitadas
     * @param descripcion descripción de la refacción
     * @param precioUnitario precio por pieza
     * @param importe cantidad por precio unitario
     */
    public OrdenRefaccion(OrdenReparacion orden, int cantidad, String descripcion,
                          BigDecimal precioUnitario, BigDecimal importe) {
        this.orden = orden;
        this.cantidad = cantidad;
        this.descripcion = descripcion;
        this.precioUnitario = precioUnitario;
        this.importe = importe;
    }

    public Long getId() { return id; }
    public OrdenReparacion getOrden() { return orden; }
    public int getCantidad() { return cantidad; }
    public String getDescripcion() { return descripcion; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public BigDecimal getImporte() { return importe; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
}
