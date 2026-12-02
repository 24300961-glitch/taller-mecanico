package mx.tallermecanico.app.ordenes;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Acceso a la evidencia fotográfica de las órdenes. */
public interface OrdenEvidenciaRepository extends JpaRepository<OrdenEvidencia, Long> {

    /** Lista la evidencia de una orden en orden de captura.
     * @param ordenId orden consultada
     * @return evidencias registradas
     */
    List<OrdenEvidencia> findByOrdenIdOrderByIdAsc(Long ordenId);

    /** Busca una evidencia dentro de una orden concreta.
     * @param id identificador de la evidencia
     * @param ordenId orden a la que debe pertenecer
     * @return evidencia encontrada, si pertenece a la orden
     */
    Optional<OrdenEvidencia> findByIdAndOrdenId(Long id, Long ordenId);

    /** Cuenta la evidencia de un tipo dentro de una orden.
     * @param ordenId orden consultada
     * @param tipo tipo de evidencia
     * @return número de archivos de ese tipo
     */
    long countByOrdenIdAndTipo(Long ordenId, OrdenEvidencia.Tipo tipo);
}
