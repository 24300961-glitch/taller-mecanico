package mx.tallermecanico.app.auth;

import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import java.time.Instant;

/** Registro de intentos de acceso para control de rate limiting. */
@Entity
@Table(name = "intentos_acceso", indexes = {
        @Index(name = "idx_intentos_identificador_tipo", columnList = "identificador, tipo"),
        @Index(name = "idx_intentos_bloqueado", columnList = "bloqueado_hasta")
})
@EntityListeners(AuditingEntityListener.class)
public class IntentosAcceso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String identificador;

    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(nullable = false)
    private int intentosFallidos = 0;

    @Column(name = "bloqueado_hasta")
    private Instant bloqueadoHasta;

    @Column(name = "ultimo_intento", nullable = false)
    private Instant ultimoIntento;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @CreatedDate
    private Instant creadoEn;

    @Column(name = "actualizado_en")
    private Instant actualizadoEn;

    protected IntentosAcceso() {}

    public IntentosAcceso(String identificador, String tipo, int intentosFallidos, Instant ultimoIntento, Instant creadoEn) {
        this.identificador = identificador;
        this.tipo = tipo;
        this.intentosFallidos = intentosFallidos;
        this.ultimoIntento = ultimoIntento;
        this.creadoEn = creadoEn;
    }

    public Long getId() { return id; }
    public String getIdentificador() { return identificador; }
    public String getTipo() { return tipo; }
    public int getIntentosFallidos() { return intentosFallidos; }
    public Instant getBloqueadoHasta() { return bloqueadoHasta; }
    public Instant getUltimoIntento() { return ultimoIntento; }
    public Instant getCreadoEn() { return creadoEn; }
    public Instant getActualizadoEn() { return actualizadoEn; }

    public void setIntentosFallidos(int intentosFallidos) { this.intentosFallidos = intentosFallidos; }
    public void setBloqueadoHasta(Instant bloqueadoHasta) { this.bloqueadoHasta = bloqueadoHasta; }
    public void setUltimoIntento(Instant ultimoIntento) { this.ultimoIntento = ultimoIntento; }
    public void setActualizadoEn(Instant actualizadoEn) { this.actualizadoEn = actualizadoEn; }
}
