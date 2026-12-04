package mx.tallermecanico.app.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/** Repositorio de intentos de acceso para rate limiting. */
public interface IntentosAccesoRepository extends JpaRepository<IntentosAcceso, Long> {
    Optional<IntentosAcceso> findByIdentificadorAndTipo(String identificador, String tipo);
}
