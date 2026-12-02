package mx.tallermecanico.app.ordenes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Acceso a los renglones de refacciones de una orden. */
public interface OrdenRefaccionRepository extends JpaRepository<OrdenRefaccion, Long> {

    /** Lista las refacciones de una orden en orden de captura.
     * @param ordenId orden consultada
     * @return refacciones registradas
     */
    List<OrdenRefaccion> findByOrdenIdOrderByIdAsc(Long ordenId);

    /** Elimina las refacciones previas al reemplazar el dictamen.
     * @param ordenId orden cuyas refacciones se reemplazan
     */
    @Modifying
    @Query("delete from OrdenRefaccion r where r.orden.id = :ordenId")
    void borrarPorOrden(@Param("ordenId") Long ordenId);
}
