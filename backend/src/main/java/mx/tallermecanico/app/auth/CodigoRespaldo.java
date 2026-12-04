package mx.tallermecanico.app.auth;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "auth_backup_codes")
public class CodigoRespaldo {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "user_id") private UserAccount user;
    @Column(name = "codigo_hash", nullable = false, length = 100) private String codigoHash;
    @Column(name = "usado_en") private Instant usadoEn;
    protected CodigoRespaldo() {}
    public CodigoRespaldo(UserAccount user, String codigoHash) { this.user = user; this.codigoHash = codigoHash; }
    public String getCodigoHash() { return codigoHash; }
    public boolean isUsado() { return usadoEn != null; }
    public void consumir() { usadoEn = Instant.now(); }
}
