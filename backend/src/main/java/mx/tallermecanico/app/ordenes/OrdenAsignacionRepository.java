package mx.tallermecanico.app.ordenes;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Acceso a la bitácora de asignaciones y reasignaciones. */
public interface OrdenAsignacionRepository extends JpaRepository<OrdenAsignacion, Long> {

    /** Lista las asignaciones de una orden en orden cronológico.
     * @param ordenId orden consultada
     * @return asignaciones registradas
     */
    List<OrdenAsignacion> findByOrdenIdOrderByIdAsc(Long ordenId);
}
