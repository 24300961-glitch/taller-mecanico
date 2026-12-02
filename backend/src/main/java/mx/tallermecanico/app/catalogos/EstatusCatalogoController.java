package mx.tallermecanico.app.catalogos;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Catálogo global de estatus para talleres y formularios administrativos. */
@RestController
@RequestMapping({"/api/estatus", "/api/workshop-statuses"})
public class EstatusCatalogoController {

    private final EstatusCatalogoService service;

    /** Construye el controlador del catálogo.
     * @param service consulta del catálogo
     */
    public EstatusCatalogoController(EstatusCatalogoService service) {
        this.service = service;
    }

    /** Devuelve los estatus activos, por ejemplo ACTIVO y BAJA.
     * @return lista ordenada de estatus
     */
    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_ADMINISTRADOR_DE_TALLER','ROLE_RECEPCIONISTA')")
    public List<Map<String, Object>> listar() {
        return service.listar().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("clave", e.getClave());
            m.put("nombre", e.getNombre());
            m.put("descripcion", e.getDescripcion());
            m.put("orden", e.getOrden());
            m.put("activo", e.isActivo());
            return m;
        }).toList();
    }
}
