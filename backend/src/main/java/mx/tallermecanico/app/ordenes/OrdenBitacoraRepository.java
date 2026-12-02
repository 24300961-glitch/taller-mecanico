package mx.tallermecanico.app.ordenes;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Acceso a la trazabilidad funcional de las órdenes. */
public interface OrdenBitacoraRepository extends JpaRepository<OrdenBitacora, Long> {

    /** Lista los eventos de una orden ordenados cronológicamente.
     * @param ordenId orden consultada
     * @return eventos de trazabilidad
     */
    List<OrdenBitacora> findByOrdenIdOrderByCreatedAtAscIdAsc(Long ordenId);
}
