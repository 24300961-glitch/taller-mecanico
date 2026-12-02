package mx.tallermecanico.app.ordenes;

import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

/** Evidencia fotográfica asociada a una orden (ingreso o diagnóstico). */
@Entity
@Table(name = "orden_evidencias", indexes = @Index(name = "idx_evidencias_orden", columnList = "orden_id"))
@EntityListeners(AuditingEntityListener.class)
public class OrdenEvidencia {

    /** Momento del proceso al que corresponde la evidencia. */
    public enum Tipo { INGRESO, DIAGNOSTICO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false)
    private OrdenReparacion orden;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Tipo tipo;

    @Column(nullable = false, length = 500)
    private String ruta;

    @Column(length = 255)
    private String nombreOriginal;

    @Column(length = 100)
    private String contentType;

    private Long tamanoBytes;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(length = 190, updatable = false)
    private String createdBy;

    protected OrdenEvidencia() {}

    /** Registra una evidencia ya almacenada en disco.
     * @param orden orden asociada
     * @param tipo ingreso o diagnóstico
     * @param ruta ruta pública del archivo
     * @param nombreOriginal nombre original del archivo
     * @param contentType tipo MIME validado
     * @param tamanoBytes tamaño en bytes
     */
    public OrdenEvidencia(OrdenReparacion orden, Tipo tipo, String ruta, String nombreOriginal,
                          String contentType, Long tamanoBytes) {
        this.orden = orden;
        this.tipo = tipo;
        this.ruta = ruta;
        this.nombreOriginal = nombreOriginal;
        this.contentType = contentType;
        this.tamanoBytes = tamanoBytes;
    }

    public Long getId() { return id; }
    public OrdenReparacion getOrden() { return orden; }
    public Tipo getTipo() { return tipo; }
    public String getRuta() { return ruta; }
    public String getNombreOriginal() { return nombreOriginal; }
    public String getContentType() { return contentType; }
    public Long getTamanoBytes() { return tamanoBytes; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
}
