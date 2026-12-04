package mx.tallermecanico.app.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/** Repositorio de códigos de acceso OTP. */
public interface CodigoAccesoRepository extends JpaRepository<CodigoAcceso, Long> {
    Optional<CodigoAcceso> findTopByCorreoAndUsadoEnIsNullOrderByCreadoEnDesc(String correo);
}
