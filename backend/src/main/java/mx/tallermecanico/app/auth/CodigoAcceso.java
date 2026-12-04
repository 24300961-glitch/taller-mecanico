package mx.tallermecanico.app.auth;

import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import java.time.Instant;

/** Código de acceso de un solo uso (OTP) para login sin contraseña. */
@Entity
@Table(name = "codigos_acceso", indexes = {
        @Index(name = "idx_codigos_correo", columnList = "correo"),
        @Index(name = "idx_codigos_expira", columnList = "expira_en")
})
@EntityListeners(AuditingEntityListener.class)
public class CodigoAcceso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 190)
    private String correo;

    @Column(nullable = false, length = 128)
    private String codigoHash;

    @Column(nullable = false)
    private Instant expiraEn;

    @Column(name = "usado_en")
    private Instant usadoEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @CreatedDate
    private Instant creadoEn;

    protected CodigoAcceso() {}

    public CodigoAcceso(String correo, String codigoHash, Instant expiraEn, Instant creadoEn) {
        this.correo = correo;
        this.codigoHash = codigoHash;
        this.expiraEn = expiraEn;
        this.creadoEn = creadoEn;
    }

    public Long getId() { return id; }
    public String getCorreo() { return correo; }
    public String getCodigoHash() { return codigoHash; }
    public Instant getExpiraEn() { return expiraEn; }
    public Instant getUsadoEn() { return usadoEn; }
    public Instant getCreadoEn() { return creadoEn; }

    public void setUsadoEn(Instant usadoEn) { this.usadoEn = usadoEn; }
}
