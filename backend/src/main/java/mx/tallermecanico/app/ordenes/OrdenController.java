package mx.tallermecanico.app.ordenes;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** API de órdenes de reparación (órdenes de trabajo) con seguridad por rol. */
@RestController
@RequestMapping("/api/ordenes")
public class OrdenController {

    private final OrdenService service;

    /** Construye el controlador de órdenes de reparación.
     * @param service reglas del módulo de órdenes
     */
    public OrdenController(OrdenService service) {
        this.service = service;
    }

    @GetMapping("/catalogo")
    @PreAuthorize("hasAnyAuthority('ORDENES_CONSULTAR','ORDENES_REGISTRAR')")
    /** Devuelve los estados y niveles de combustible para los formularios.
     * @return catálogos del módulo
     */
    public Map<String, Object> catalogo() {
        List<Map<String, Object>> estados = java.util.Arrays.stream(EstadoOrden.values())
                .map(e -> Map.<String, Object>of("valor", e.name(), "etiqueta", e.getEtiqueta())).toList();
        List<Map<String, Object>> niveles = java.util.Arrays.stream(NivelCombustible.values())
                .map(n -> Map.<String, Object>of("valor", n.name(), "etiqueta", n.getEtiqueta())).toList();
        return Map.of("estados", estados, "nivelesCombustible", niveles);
    }

    @GetMapping("/tecnicos")
    @PreAuthorize("hasAuthority('ORDENES_ASIGNAR')")
    /** Lista los técnicos habilitados para asignar como responsables.
     * @return técnicos activos con permiso de diagnóstico
     */
    public List<Map<String, Object>> tecnicos() {
        return service.tecnicos();
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ORDENES_CONSULTAR')")
    /** Lista órdenes con filtros; los técnicos solo ven las asignadas.
     * @param estado filtro por estado
     * @param clienteId filtro por cliente
     * @param vehiculoId filtro por vehículo
     * @param q texto de búsqueda por folio, cliente o placa
     * @param page índice de página
     * @param size tamaño de página
     * @param principal usuario autenticado
     * @return página de órdenes
     */
    public Map<String, Object> listar(@RequestParam(required = false) EstadoOrden estado,
                                      @RequestParam(required = false) Long clienteId,
                                      @RequestParam(required = false) Long vehiculoId,
                                      @RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size,
                                      Principal principal) {
        return service.listar(estado, clienteId, vehiculoId, q, page, size, principal.getName());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('ORDENES_CONSULTAR')")
    /** Devuelve el detalle completo de una orden.
     * @param id identificador de la orden
     * @param principal usuario autenticado
     * @return orden con refacciones, evidencia, asignaciones y bitácora
     */
    public Map<String, Object> detalle(@PathVariable Long id, Principal principal) {
        return service.detalle(id, principal.getName());
    }

    @GetMapping("/{id}/historial")
    @PreAuthorize("hasAuthority('ORDENES_CONSULTAR')")
    /** Consulta el historial de eventos de la orden en orden cronológico.
     * @param id identificador de la orden
     * @param principal usuario autenticado
     * @return eventos de trazabilidad
     */
    public List<Map<String, Object>> historial(@PathVariable Long id, Principal principal) {
        return service.historial(id, principal.getName());
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('ORDENES_CONSULTAR')")
    /** Descarga el PDF de cierre de la orden.
     * @param id identificador de la orden
     * @param principal usuario autenticado
     * @return PDF de la orden
     */
    public ResponseEntity<org.springframework.core.io.Resource> pdf(@PathVariable Long id, Principal principal) {
        java.nio.file.Path ruta = service.pdfDe(id, principal.getName());
        return ResponseEntity.ok()
                .header("Content-Disposition", "inline; filename=\"" + ruta.getFileName() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(new org.springframework.core.io.FileSystemResource(ruta));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ORDENES_REGISTRAR')")
    /** Da de alta una orden en estado Recibida.
     * @param r datos de la recepción
     * @param principal usuario autenticado
     * @return orden creada y mensaje
     */
    public Map<String, Object> registrar(@Valid @RequestBody OrdenRequest r, Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.registrar(r, principal.getName()));
        m.put("message", "Orden " + m.get("folio") + " registrada correctamente.");
        return m;
    }

    @PutMapping("/{id}/operativos")
    @PreAuthorize("hasAuthority('ORDENES_EDITAR')")
    /** Corrige los datos operativos de una orden activa (kilometraje, combustible, síntomas, fechas).
     * @param id identificador de la orden
     * @param r datos operativos corregidos
     * @param principal usuario autenticado
     * @return orden actualizada y mensaje
     */
    public Map<String, Object> actualizarOperativos(@PathVariable Long id, @Valid @RequestBody OperativosRequest r,
                                                    Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.actualizarOperativos(id, r, principal.getName()));
        m.put("message", "Datos operativos actualizados correctamente.");
        return m;
    }

    @PostMapping(value = "/{id}/evidencias", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ORDENES_EVIDENCIA')")
    /** Adjunta evidencia fotográfica de ingreso o diagnóstico.
     * @param id identificador de la orden
     * @param tipo INGRESO o DIAGNOSTICO
     * @param archivo imagen JPG, PNG o WebP de hasta 15 MB
     * @param principal usuario autenticado
     * @return evidencia registrada y mensaje
     */
    public Map<String, Object> adjuntarEvidencia(@PathVariable Long id,
                                                 @RequestParam("tipo") OrdenEvidencia.Tipo tipo,
                                                 @RequestParam("archivo") MultipartFile archivo,
                                                 Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.adjuntarEvidencia(id, tipo, archivo, principal.getName()));
        m.put("message", "Evidencia adjuntada correctamente.");
        return m;
    }

    @PostMapping("/{id}/asignaciones")
    @PreAuthorize("hasAuthority('ORDENES_ASIGNAR')")
    /** Asigna o reasigna el responsable técnico de la orden.
     * @param id identificador de la orden
     * @param r técnico y motivo de reasignación
     * @param principal usuario autenticado
     * @return orden actualizada y mensaje
     */
    public Map<String, Object> asignar(@PathVariable Long id, @Valid @RequestBody AsignarRequest r, Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.asignar(id, r, principal.getName()));
        m.put("message", "Responsable asignado correctamente.");
        return m;
    }

    @PostMapping("/{id}/enviar-diagnostico")
    @PreAuthorize("hasAuthority('ORDENES_ENVIAR_DIAGNOSTICO')")
    /** Confirma la entrega interna a diagnóstico (requiere recepción completa, evidencia de ingreso y responsable).
     * @param id identificador de la orden
     * @param principal usuario autenticado
     * @return orden actualizada y mensaje
     */
    public Map<String, Object> enviarDiagnostico(@PathVariable Long id, Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.enviarDiagnostico(id, principal.getName()));
        m.put("message", "Orden enviada a diagnóstico.");
        return m;
    }

    @PostMapping("/{id}/dictamen")
    @PreAuthorize("hasAuthority('ORDENES_DIAGNOSTICAR')")
    /** Registra el dictamen técnico con refacciones y calcula IVA.
     * @param id identificador de la orden
     * @param r dictamen, mano de obra y refacciones
     * @param principal usuario autenticado
     * @return orden actualizada y mensaje
     */
    public Map<String, Object> dictamen(@PathVariable Long id, @Valid @RequestBody DictamenRequest r, Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.registrarDictamen(id, r, principal.getName()));
        m.put("message", "Dictamen registrado correctamente.");
        return m;
    }

    @PostMapping("/{id}/cierre")
    @PreAuthorize("hasAuthority('ORDENES_CERRAR')")
    /** Captura las firmas, genera el PDF y finaliza la orden.
     * @param id identificador de la orden
     * @param r firma del cliente y del taller, nombre del administrador
     * @param principal usuario autenticado
     * @return orden finalizada y mensaje
     */
    public Map<String, Object> cerrar(@PathVariable Long id, @Valid @RequestBody CierreRequest r, Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.cerrar(id, r, principal.getName()));
        m.put("message", "Orden cerrada correctamente. El PDF de cierre quedó en el historial del vehículo como evidencia de firma.");
        return m;
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAuthority('ORDENES_CANCELAR')")
    /** Cancela una orden en estado Recibida; solo el Administrador tiene este permiso.
     * @param id identificador de la orden
     * @param r motivo obligatorio
     * @param principal usuario autenticado
     * @return orden cancelada y mensaje
     */
    public Map<String, Object> cancelar(@PathVariable Long id, @Valid @RequestBody CancelarRequest r, Principal principal) {
        Map<String, Object> m = new LinkedHashMap<>(service.cancelar(id, r, principal.getName()));
        m.put("message", "Orden cancelada. El folio y su historial se conservan y el bloqueo diario quedó liberado.");
        return m;
    }
}
