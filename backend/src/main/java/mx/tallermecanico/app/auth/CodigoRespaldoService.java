package mx.tallermecanico.app.auth;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CodigoRespaldoService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final CodigoRespaldoRepository codigos;
    private final PasswordEncoder encoder;
    public CodigoRespaldoService(CodigoRespaldoRepository codigos, PasswordEncoder encoder) {
        this.codigos = codigos; this.encoder = encoder;
    }
    @Transactional
    public List<String> generar(UserAccount user) {
        codigos.deleteByUser(user);
        List<String> visibles = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            StringBuilder raw = new StringBuilder(12);
            for (int j = 0; j < 12; j++) raw.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
            String formatted = raw.substring(0, 4) + "-" + raw.substring(4, 8) + "-" + raw.substring(8);
            visibles.add(formatted);
            codigos.save(new CodigoRespaldo(user, encoder.encode(formatted)));
        }
        user.setBackupCodeMfaEnabled(true);
        return visibles;
    }
    @Transactional
    public boolean consumir(UserAccount user, String raw) {
        if (raw == null) return false;
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (CodigoRespaldo codigo : codigos.findByUserAndUsadoEnIsNull(user)) {
            if (encoder.matches(normalized, codigo.getCodigoHash())) {
                codigo.consumir();
                return true;
            }
        }
        return false;
    }
    @Transactional(readOnly = true)
    public long restantes(UserAccount user) { return codigos.findByUserAndUsadoEnIsNull(user).size(); }
}
