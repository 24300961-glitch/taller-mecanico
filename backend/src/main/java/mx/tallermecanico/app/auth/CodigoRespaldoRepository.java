package mx.tallermecanico.app.auth;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodigoRespaldoRepository extends JpaRepository<CodigoRespaldo, Long> {
    List<CodigoRespaldo> findByUserAndUsadoEnIsNull(UserAccount user);
    void deleteByUser(UserAccount user);
}
