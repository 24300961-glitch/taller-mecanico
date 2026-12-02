package mx.tallermecanico.app.catalogos;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Expone el catálogo global de estatus usado por talleres y formularios. */
@Service
public class EstatusCatalogoService {

    private final EstatusCatalogoRepository repository;

    /** Construye el servicio del catálogo.
     * @param repository acceso a los estatus persistidos
     */
    public EstatusCatalogoService(EstatusCatalogoRepository repository) {
        this.repository = repository;
    }

    /** Lista los estatus activos en orden de presentación.
     * @return catálogo disponible
     */
    @Transactional(readOnly = true)
    public List<EstatusCatalogo> listar() {
        return repository.findAllByActivoTrueOrderByOrdenAsc();
    }
}
