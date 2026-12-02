package mx.tallermecanico.app.catalogos;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EstatusCatalogoRepository extends JpaRepository<EstatusCatalogo, Long> {

    /** Lista los estatus activos en el orden de presentación.
     * @return estatus disponibles
     */
    List<EstatusCatalogo> findAllByActivoTrueOrderByOrdenAsc();
}
