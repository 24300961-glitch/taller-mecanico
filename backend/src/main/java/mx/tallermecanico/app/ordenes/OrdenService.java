package mx.tallermecanico.app.ordenes;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.UserAccount;
import mx.tallermecanico.app.auth.UserRepository;
import mx.tallermecanico.app.clientes.Cliente;
import mx.tallermecanico.app.clientes.ClienteRepository;
import mx.tallermecanico.app.common.Texto;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.seguridad.Permiso;
import mx.tallermecanico.app.taller.Taller;
import mx.tallermecanico.app.taller.TallerService;
import mx.tallermecanico.app.vehiculos.HistorialVehiculo;
import mx.tallermecanico.app.vehiculos.HistorialVehiculoRepository;
import mx.tallermecanico.app.vehiculos.Vehiculo;
import mx.tallermecanico.app.vehiculos.VehiculoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Reglas de negocio de las órdenes de reparación: folio único, bloqueo de ingreso diario,
 * transiciones de estado, dictamen con IVA, cierre en PDF y trazabilidad. */
@Service
public class OrdenService {

    private static final BigDecimal TASA_IVA = new BigDecimal("0.16");
    private static final List<EstadoOrden> ESTADOS_ACTIVOS =
            List.of(EstadoOrden.RECIBIDA, EstadoOrden.PENDIENTE_DIAGNOSTICO, EstadoOrden.DIAGNOSTICADA);

    private final OrdenReparacionRepository ordenes;
    private final OrdenRefaccionRepository refacciones;
    private final OrdenEvidenciaRepository evidencias;
    private final OrdenAsignacionRepository asignaciones;
    private final OrdenBitacoraRepository bitacora;
    private final ClienteRepository clientes;
    private final VehiculoRepository vehiculos;
    private final UserRepository usuarios;
    private final TallerService taller;
    private final OrdenEvidenciaStorage evidenciaStorage;
    private final OrdenFirmaStorage firmaStorage;
    private final OrdenPdfService pdf;
    private final HistorialVehiculoRepository historialVehiculos;
    private final AuditService audit;

    /** Construye el servicio de órdenes de reparación.
     * @param ordenes repositorio de órdenes
     * @param refacciones repositorio de refacciones
     * @param evidencias repositorio de evidencia
     * @param asignaciones repositorio de asignaciones
     * @param bitacora repositorio de trazabilidad
     * @param clientes repositorio de clientes
     * @param vehiculos repositorio de vehículos
     * @param usuarios repositorio de cuentas
     * @param taller reglas de talleres
     * @param evidenciaStorage almacenamiento de evidencia
     * @param firmaStorage almacenamiento de firmas
     * @param pdf generador de PDF de cierre
     * @param historialVehiculos historial del vehículo
     * @param audit registro de auditoría
     */
    public OrdenService(OrdenReparacionRepository ordenes, OrdenRefaccionRepository refacciones,
                        OrdenEvidenciaRepository evidencias, OrdenAsignacionRepository asignaciones,
                        OrdenBitacoraRepository bitacora, ClienteRepository clientes, VehiculoRepository vehiculos,
                        UserRepository usuarios, TallerService taller, OrdenEvidenciaStorage evidenciaStorage,
                        OrdenFirmaStorage firmaStorage, OrdenPdfService pdf,
                        HistorialVehiculoRepository historialVehiculos, AuditService audit) {
        this.ordenes = ordenes;
        this.refacciones = refacciones;
        this.evidencias = evidencias;
        this.asignaciones = asignaciones;
        this.bitacora = bitacora;
        this.clientes = clientes;
        this.vehiculos = vehiculos;
        this.usuarios = usuarios;
        this.taller = taller;
        this.evidenciaStorage = evidenciaStorage;
        this.firmaStorage = firmaStorage;
        this.pdf = pdf;
        this.historialVehiculos = historialVehiculos;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ Consultas

    /** Lista órdenes con filtros y alcance por técnico.
     * @param estado filtro por estado; puede ser null
     * @param clienteId filtro por cliente; puede ser null
     * @param vehiculoId filtro por vehículo; puede ser null
     * @param texto filtro por folio, cliente o placa; puede ser null
     * @param pagina índice de página desde cero
     * @param tamano tamaño de página acotado a 100
     * @param email correo del usuario autenticado
     * @return página de órdenes en formato de vista
     */
    @Transactional(readOnly = true)
    public Map<String, Object> listar(EstadoOrden estado, Long clienteId, Long vehiculoId, String texto,
                                      int pagina, int tamano, String email) {
        Long alcance = alcanceTecnico(email);
        Pageable pageable = PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 100),
                Sort.by(Sort.Direction.DESC, "fechaEntrada"));
        Page<OrdenReparacion> resultado = ordenes.buscar(estado, clienteId, vehiculoId, alcance,
                Texto.limpiar(texto), pageable);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("contenido", resultado.getContent().stream().map(OrdenService::vistaResumen).toList());
        m.put("pagina", resultado.getNumber());
        m.put("totalPaginas", resultado.getTotalPages());
        m.put("total", resultado.getTotalElements());
        m.put("alcancePropio", alcance != null);
        return m;
    }

    /** Devuelve el detalle completo de una orden (incluye refacciones, evidencia, asignaciones y bitácora).
     * @param id identificador de la orden
     * @param email correo del usuario autenticado
     * @return vista detallada de la orden
     */
    @Transactional(readOnly = true)
    public Map<String, Object> detalle(Long id, String email) {
        OrdenReparacion orden = obtener(id);
        verificarAcceso(orden, email);
        return vistaDetalle(orden);
    }

    /** Consulta el historial de eventos de una orden en orden cronológico.
     * @param id identificador de la orden
     * @param email correo del usuario autenticado
     * @return eventos de trazabilidad
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> historial(Long id, String email) {
        OrdenReparacion orden = obtener(id);
        verificarAcceso(orden, email);
        return bitacora.findByOrdenIdOrderByCreatedAtAscIdAsc(orden.getId()).stream()
                .map(OrdenService::vistaBitacora).toList();
    }

    /** Lista los técnicos habilitados para asignar como responsables.
     * @return técnicos activos con permiso de diagnóstico
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> tecnicos() {
        return usuarios.activosConPermiso(Permiso.ORDENES_DIAGNOSTICAR).stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("nombre", u.getFullName());
            m.put("email", u.getEmail());
            m.put("rol", u.getRol() == null ? null : u.getRol().getNombre());
            return m;
        }).toList();
    }

    /** Resuelve el PDF de cierre de una orden para su descarga.
     * @param id identificador de la orden
     * @param email correo del usuario autenticado
     * @return ruta absoluta del PDF
     */
    @Transactional(readOnly = true)
    public Path pdfDe(Long id, String email) {
        OrdenReparacion orden = obtener(id);
        verificarAcceso(orden, email);
        String ruta = orden.getPdfPath();
        if (ruta == null) throw new NegocioException(HttpStatus.NOT_FOUND, "La orden aún no tiene PDF de cierre.");
        Path archivo = pdf.recurso(ruta.substring(ruta.lastIndexOf('/') + 1));
        if (archivo == null || !Files.isRegularFile(archivo)) {
            throw new NegocioException(HttpStatus.NOT_FOUND, "El PDF de cierre de la orden no está disponible.");
        }
        return archivo;
    }

    // ------------------------------------------------------------------ Comandos

    /** Da de alta una orden en estado Recibida aplicando el bloqueo diario.
     * @param r datos de la recepción
     * @param email correo del asesor que registra; puede ser null
     * @return vista de la orden creada
     * @throws NegocioException si faltan datos, hay bloqueo diario o folio duplicado
     */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public Map<String, Object> registrar(OrdenRequest r, String email) {
        Cliente cliente = clienteActivo(r.clienteId());
        Vehiculo vehiculo = vehiculoActivo(r.vehiculoId(), cliente.getId());
        Taller ubicacion = tallerDe(r.tallerId(), vehiculo);
        Instant entrada = r.fechaEntrada() == null ? Instant.now() : r.fechaEntrada();
        Integer km = r.kilometraje();
        NivelCombustible nivel = r.nivelCombustible();
        String sintomas = Texto.limpiar(r.sintomas());
        validarBloqueoDiario(cliente.getId(), vehiculo.getId(), entrada);
        UserAccount asesor = email == null ? null : usuarios.findByEmail(email).orElse(null);
        OrdenReparacion orden = new OrdenReparacion(folioTemporal(), cliente, vehiculo, ubicacion, asesor, entrada,
                km, nivel, sintomas, r.fechaSalidaEstimada(), esRecepcionCompleta(km, nivel, sintomas));
        orden = ordenes.saveAndFlush(orden);
        orden.setFolio(folioDesdeId(orden.getId()));
        orden = ordenes.save(orden);
        registrarBitacora(orden, OrdenBitacora.Tipo.CREACION, null, EstadoOrden.RECIBIDA.name(),
                "Orden creada en recepción");
        audit.record("ORDEN_REPARACION", orden.getId(), "ORDEN_REGISTRADA",
                "folio=" + orden.getFolio() + " cliente=" + cliente.getId() + " vehiculo=" + vehiculo.getId());
        return vistaResumen(orden);
    }

    /** Corrige los datos operativos mientras la orden siga activa.
     * @param id identificador de la orden
     * @param r datos operativos corregidos
     * @param email correo del usuario autenticado
     * @return vista de la orden actualizada
     */
    @Transactional
    public Map<String, Object> actualizarOperativos(Long id, OperativosRequest r, String email) {
        OrdenReparacion orden = obtener(id);
        verificarAcceso(orden, email);
        exigirActiva(orden, "corregir sus datos operativos");
        Integer km = r.kilometraje();
        NivelCombustible nivel = r.nivelCombustible();
        String sintomas = Texto.limpiar(r.sintomas());
        orden.actualizarOperativos(km, nivel, sintomas, r.fechaSalidaEstimada(), r.fechaSalidaReal(),
                esRecepcionCompleta(km, nivel, sintomas));
        ordenes.save(orden);
        registrarBitacora(orden, OrdenBitacora.Tipo.ESTADO, orden.getEstado().name(), orden.getEstado().name(),
                "Datos operativos actualizados");
        audit.record("ORDEN_REPARACION", orden.getId(), "ORDEN_OPERATIVOS_ACTUALIZADOS", "folio=" + orden.getFolio());
        return vistaResumen(orden);
    }

    /** Adjunta evidencia fotográfica de ingreso o de diagnóstico.
     * El archivo se valida y almacena antes de asociarlo a la orden.
     * @param id identificador de la orden
     * @param tipo momento del proceso al que corresponde la evidencia
     * @param archivo imagen JPG, PNG o WebP de hasta 15 MB
     * @param email correo del usuario autenticado
     * @return vista de la evidencia registrada
     */
    @Transactional
    public Map<String, Object> adjuntarEvidencia(Long id, OrdenEvidencia.Tipo tipo, MultipartFile archivo, String email) {
        OrdenReparacion orden = obtener(id);
        verificarAcceso(orden, email);
        exigirActiva(orden, "adjuntar evidencia");
        if (tipo == OrdenEvidencia.Tipo.INGRESO && orden.getEstado() != EstadoOrden.RECIBIDA) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "La evidencia de ingreso solo se adjunta mientras la orden está en estado Recibida.");
        }
        if (tipo == OrdenEvidencia.Tipo.DIAGNOSTICO && orden.getEstado() == EstadoOrden.RECIBIDA) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "La evidencia de diagnóstico se adjunta a partir del envío a diagnóstico.");
        }
        String ruta = evidenciaStorage.guardar(archivo);
        OrdenEvidencia evidencia = evidencias.save(new OrdenEvidencia(orden, tipo, ruta,
                nombreArchivo(archivo.getOriginalFilename()), archivo.getContentType(), archivo.getSize()));
        registrarBitacora(orden, OrdenBitacora.Tipo.EVIDENCIA, orden.getEstado().name(), orden.getEstado().name(),
                "Evidencia de " + tipo.name().toLowerCase() + " adjuntada");
        audit.record("ORDEN_REPARACION", orden.getId(), "ORDEN_EVIDENCIA_ADJUNTADA", "tipo=" + tipo.name());
        return vistaEvidencia(evidencia);
    }

    /** Asigna o reasigna el responsable técnico guardando la bitácora del movimiento.
     * @param id identificador de la orden
     * @param r técnico seleccionado y motivo de reasignación
     * @param email correo del usuario autenticado
     * @return vista de la orden actualizada
     * @throws NegocioException si el técnico no está habilitado o falta el motivo de reasignación
     */
    @Transactional
    public Map<String, Object> asignar(Long id, AsignarRequest r, String email) {
        OrdenReparacion orden = obtener(id);
        exigirActiva(orden, "asignar responsable");
        UserAccount tecnico = tecnicoHabilitado(r.tecnicoId());
        UserAccount anterior = orden.getTecnico();
        boolean yaAsignado = anterior != null && anterior.getId().equals(tecnico.getId());
        if (yaAsignado) {
            throw new NegocioException(HttpStatus.CONFLICT, "El técnico seleccionado ya es el responsable de la orden.");
        }
        boolean reasignacion = anterior != null;
        String motivo = Texto.limpiar(r.motivo());
        if (reasignacion && motivo == null) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados: hay datos inválidos o incompletos.",
                    Map.of("errores", Map.of("motivo", "Indica el motivo de la reasignación.")));
        }
        orden.asignarTecnico(tecnico);
        ordenes.save(orden);
        asignaciones.save(new OrdenAsignacion(orden, tecnico, anterior,
                reasignacion ? OrdenAsignacion.Tipo.REASIGNACION : OrdenAsignacion.Tipo.ASIGNACION, motivo));
        registrarBitacora(orden, reasignacion ? OrdenBitacora.Tipo.REASIGNACION : OrdenBitacora.Tipo.ASIGNACION,
                orden.getEstado().name(), orden.getEstado().name(),
                "Responsable: " + tecnico.getFullName() + (motivo == null ? "" : " · " + motivo));
        audit.record("ORDEN_REPARACION", orden.getId(),
                reasignacion ? "ORDEN_REASIGNADA" : "ORDEN_ASIGNADA",
                "tecnico=" + tecnico.getId() + (motivo == null ? "" : "; motivo=" + motivo));
        return vistaResumen(orden);
    }

    /** Confirma la entrega interna a diagnóstico validando sus precondiciones.
     * @param id identificador de la orden
     * @param email correo del usuario autenticado
     * @return vista de la orden actualizada
     * @throws NegocioException si falta evidencia fotográfica mínima, la recepción está incompleta o no hay responsable asignado
     */
    @Transactional
    public Map<String, Object> enviarDiagnostico(Long id, String email) {
        OrdenReparacion orden = obtener(id);
        if (orden.getEstado() != EstadoOrden.RECIBIDA) {
            throw new NegocioException(HttpStatus.CONFLICT, "La orden ya no está en estado Recibida.");
        }
        if (!orden.isRecepcionCompleta()) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "Completa la recepción (kilometraje, combustible y síntomas) antes de enviarla a diagnóstico.",
                    Map.of("codigo", "RECEPCION_INCOMPLETA"));
        }
        if (evidencias.countByOrdenIdAndTipo(orden.getId(), OrdenEvidencia.Tipo.INGRESO) < 1) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "Adjunta al menos una fotografía de ingreso antes de enviar la orden a diagnóstico.",
                    Map.of("codigo", "SIN_EVIDENCIA"));
        }
        if (orden.getTecnico() == null) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "Asigna un responsable habilitado antes de enviar la orden a diagnóstico.",
                    Map.of("codigo", "SIN_RESPONSABLE"));
        }
        EstadoOrden antes = orden.getEstado();
        orden.cambiarEstado(EstadoOrden.PENDIENTE_DIAGNOSTICO);
        ordenes.save(orden);
        registrarBitacora(orden, OrdenBitacora.Tipo.ESTADO, antes.name(), orden.getEstado().name(),
                "Entrega interna a diagnóstico confirmada");
        audit.record("ORDEN_REPARACION", orden.getId(), "ORDEN_ENVIADA_DIAGNOSTICO", "folio=" + orden.getFolio());
        return vistaResumen(orden);
    }

    /** Registra el dictamen técnico con refacciones y calcula subtotal, IVA y total.
     * @param id identificador de la orden
     * @param r dictamen, mano de obra y refacciones
     * @param email correo del usuario autenticado
     * @return vista de la orden actualizada
     */
    @Transactional
    public Map<String, Object> registrarDictamen(Long id, DictamenRequest r, String email) {
        OrdenReparacion orden = obtener(id);
        verificarAcceso(orden, email);
        if (orden.getEstado() == EstadoOrden.RECIBIDA) {
            throw new NegocioException(HttpStatus.CONFLICT, "La orden aún no ha sido enviada a diagnóstico.");
        }
        exigirActiva(orden, "registrar el dictamen");
        String dictamen = Texto.limpiar(r.dictamen());
        if (dictamen == null) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados: hay datos inválidos o incompletos.",
                    Map.of("errores", Map.of("dictamen", "El dictamen técnico es obligatorio.")));
        }
        BigDecimal manoObra = redondear(r.manoObra() == null ? BigDecimal.ZERO : r.manoObra());
        BigDecimal sumaRefacciones = BigDecimal.ZERO;
        List<OrdenRefaccion> nuevos = new ArrayList<>();
        if (r.refacciones() != null) {
            for (DictamenRequest.RefaccionRequest rf : r.refacciones()) {
                if (rf.cantidad() == null || rf.cantidad() < 1) {
                    throw new NegocioException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados: hay datos inválidos o incompletos.",
                            Map.of("errores", Map.of("refacciones", "Cada refacción requiere una cantidad de al menos 1.")));
                }
                String descripcion = Texto.limpiar(rf.descripcion());
                if (descripcion == null) {
                    throw new NegocioException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados: hay datos inválidos o incompletos.",
                            Map.of("errores", Map.of("refacciones", "Describe cada refacción.")));
                }
                BigDecimal precio = redondear(rf.precioUnitario() == null ? BigDecimal.ZERO : rf.precioUnitario());
                BigDecimal importe = redondear(precio.multiply(BigDecimal.valueOf(rf.cantidad())));
                sumaRefacciones = sumaRefacciones.add(importe);
                nuevos.add(new OrdenRefaccion(orden, rf.cantidad(), descripcion, precio, importe));
            }
        }
        BigDecimal subtotal = redondear(sumaRefacciones.add(manoObra));
        BigDecimal iva = redondear(subtotal.multiply(TASA_IVA));
        BigDecimal total = redondear(subtotal.add(iva));
        refacciones.borrarPorOrden(orden.getId());
        EstadoOrden antes = orden.getEstado();
        orden.registrarDictamen(dictamen, manoObra, subtotal, iva, total);
        orden.cambiarEstado(EstadoOrden.DIAGNOSTICADA);
        ordenes.save(orden);
        refacciones.saveAll(nuevos);
        registrarBitacora(orden, OrdenBitacora.Tipo.DICTAMEN, antes.name(), orden.getEstado().name(),
                "Dictamen registrado · " + nuevos.size() + " refacción(es) · total " + total.toPlainString());
        audit.record("ORDEN_REPARACION", orden.getId(), "ORDEN_DICTAMEN", "folio=" + orden.getFolio() + " total=" + total);
        return vistaResumen(orden);
    }

    /** Captura las firmas (cliente y taller), genera el PDF inmutable y finaliza la orden.
     * @param id identificador de la orden
     * @param r firmas del cliente y del taller (imagen + nombre opcional)
     * @param email correo del usuario autenticado
     * @return vista de la orden finalizada
     */
    @Transactional
    public Map<String, Object> cerrar(Long id, CierreRequest r, String email) {
        OrdenReparacion orden = obtener(id);
        verificarAcceso(orden, email);
        if (orden.getEstado() != EstadoOrden.DIAGNOSTICADA) {
            throw new NegocioException(HttpStatus.CONFLICT, "Solo se puede cerrar una orden con dictamen (Diagnosticada).");
        }
        if (r.firmaClienteImagen() == null || r.firmaClienteImagen().isBlank()
                || r.firmaTallerImagen() == null || r.firmaTallerImagen().isBlank()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados: hay datos inválidos o incompletos.",
                    Map.of("errores", Map.of(
                            "firmaClienteImagen", "Captura la firma del cliente.",
                            "firmaTallerImagen", "Captura la firma del representante del taller.")));
        }
        // El archivo se asocia a la orden únicamente cuando su almacenamiento terminó con éxito.
        String rutaCliente = firmaStorage.guardar(r.firmaClienteImagen(), "cliente");
        String rutaTaller = firmaStorage.guardar(r.firmaTallerImagen(), "taller");
        String nombreCliente = Texto.limpiar(r.firmaCliente());
        String nombreTaller = Texto.limpiar(r.firmaTaller());
        String nombreAdmin = Texto.limpiar(r.nombreAdministrador());
        if (nombreCliente == null) {
            nombreCliente = orden.getCliente() == null ? "Cliente" : orden.getCliente().getNombreCompleto();
        }
        if (nombreTaller == null) {
            nombreTaller = orden.getTaller() == null ? "Taller" : orden.getTaller().getNombre();
        }
        if (nombreAdmin == null) {
            nombreAdmin = "Administrador del sistema";
        }
        Instant ahora = Instant.now();
        // Sella la fecha y hora exacta de cada firma antes de componer el PDF.
        orden.registrarFirmas(nombreCliente, rutaCliente, ahora, nombreTaller, rutaTaller, ahora);
        // Guarda el nombre del administrador para la firma física en el PDF.
        orden.setNombreAdministrador(nombreAdmin);
        List<OrdenRefaccion> renglones = refacciones.findByOrdenIdOrderByIdAsc(orden.getId());
        List<OrdenEvidencia> fotos = evidencias.findByOrdenIdOrderByIdAsc(orden.getId());
        String pdfPath = pdf.generar(orden, renglones, fotos);
        // El PDF generado se registra como evidencia para comprobar que se firmó.
        evidencias.save(new OrdenEvidencia(orden, OrdenEvidencia.Tipo.DIAGNOSTICO,
                pdfPath, "cierre-" + orden.getFolio() + ".pdf", "application/pdf", null));
        registrarBitacora(orden, OrdenBitacora.Tipo.EVIDENCIA, orden.getEstado().name(), orden.getEstado().name(),
                "PDF de cierre registrado como evidencia de firma");
        orden.actualizarOperativos(orden.getKilometraje(), orden.getNivelCombustible(), orden.getSintomas(),
                orden.getFechaSalidaEstimada(), ahora, orden.isRecepcionCompleta());
        orden.finalizar(pdfPath, ahora);
        ordenes.save(orden);
        registrarHistorialVehiculo(orden);
        registrarBitacora(orden, OrdenBitacora.Tipo.CIERRE, EstadoOrden.DIAGNOSTICADA.name(),
                EstadoOrden.FINALIZADA.name(), "Cierre con firmas del cliente y del taller, PDF generado y subido como evidencia");
        audit.record("ORDEN_REPARACION", orden.getId(), "ORDEN_CERRADA", "folio=" + orden.getFolio() + " pdf=" + pdfPath);
        return vistaDetalle(orden);
    }

    /** Cancela una orden en estado Recibida conservando folio, evidencia e historial.
     * La cancelación libera el bloqueo diario porque deja de contar como orden activa.
     * @param id identificador de la orden
     * @param r motivo obligatorio de la cancelación
     * @param email correo del administrador que cancela
     * @return vista de la orden cancelada
     */
    @Transactional
    public Map<String, Object> cancelar(Long id, CancelarRequest r, String email) {
        OrdenReparacion orden = obtener(id);
        if (orden.getEstado() != EstadoOrden.RECIBIDA) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "Solo se puede cancelar una orden en estado Recibida. El estado actual es "
                            + orden.getEstado().getEtiqueta() + ".");
        }
        String motivo = Texto.limpiar(r.motivo());
        if (motivo == null || motivo.length() < 5) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados: hay datos inválidos o incompletos.",
                    Map.of("errores", Map.of("motivo", "El motivo de la cancelación es obligatorio (mínimo 5 caracteres).")));
        }
        orden.cancelar(motivo, email, Instant.now());
        ordenes.save(orden);
        registrarBitacora(orden, OrdenBitacora.Tipo.CANCELACION, EstadoOrden.RECIBIDA.name(),
                EstadoOrden.CANCELADA.name(), "Cancelada: " + motivo);
        audit.record("ORDEN_REPARACION", orden.getId(), "ORDEN_CANCELADA",
                "folio=" + orden.getFolio() + "; motivo=" + motivo);
        return vistaResumen(orden);
    }

    // ------------------------------------------------------------------ Reglas y validaciones

    /** Comprueba que no exista otra orden activa del mismo cliente y vehículo el mismo día.
     * @param clienteId cliente propietario
     * @param vehiculoId vehículo atendido
     * @param momento fecha/hora de entrada que define el día
     * @throws NegocioException 409 cuando ya existe una orden activa ese día
     */
    private void validarBloqueoDiario(Long clienteId, Long vehiculoId, Instant momento) {
        ZoneId zona = ZoneId.systemDefault();
        LocalDate dia = momento.atZone(zona).toLocalDate();
        Instant inicio = dia.atStartOfDay(zona).toInstant();
        Instant fin = dia.plusDays(1).atStartOfDay(zona).toInstant();
        if (ordenes.contarActivasDelDia(clienteId, vehiculoId, ESTADOS_ACTIVOS, inicio, fin) > 0) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "Ya existe una orden activa hoy para este cliente y vehículo. Finalízala o cancélala antes de registrar otra.",
                    Map.of("codigo", "INGRESO_DIARIO_BLOQUEADO"));
        }
    }

    /** Resuelve y valida el taller que recibe el vehículo.
     * @param tallerId taller seleccionado; puede ser null
     * @param vehiculo vehículo atendido
     * @return taller activo
     */
    private Taller tallerDe(Long tallerId, Vehiculo vehiculo) {
        if (tallerId != null) return taller.obtenerActivo(tallerId);
        if (vehiculo.getTaller() == null) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Revisa los campos marcados: hay datos inválidos o incompletos.",
                    Map.of("errores", Map.of("tallerId", "Selecciona el taller que recibe el vehículo.")));
        }
        return taller.obtenerActivo(vehiculo.getTaller().getId());
    }

    /** Busca un cliente existente y activo.
     * @param id identificador del cliente
     * @return cliente activo
     */
    private Cliente clienteActivo(Long id) {
        Cliente c = clientes.findById(id)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "No existe un cliente con ID " + id));
        if (!c.isActivo()) {
            throw new NegocioException(HttpStatus.CONFLICT, "El cliente " + c.getNombreCompleto()
                    + " está desactivado. Reactívalo antes de registrar órdenes.");
        }
        return c;
    }

    /** Busca un vehículo existente, activo y del cliente indicado.
     * @param id identificador del vehículo
     * @param clienteId cliente propietario esperado
     * @return vehículo válido
     */
    private Vehiculo vehiculoActivo(Long id, Long clienteId) {
        Vehiculo v = vehiculos.findById(id)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "No existe un vehículo con ID " + id));
        if (v.getCliente() == null || !v.getCliente().getId().equals(clienteId)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El vehículo seleccionado no pertenece al cliente indicado.");
        }
        if (!v.isActivo()) {
            throw new NegocioException(HttpStatus.CONFLICT, "El vehículo está desactivado. Reactívalo antes de registrar órdenes.");
        }
        return v;
    }

    /** Valida que la cuenta esté habilitada y tenga permiso de diagnóstico.
     * Nota de diseño: el modelo no relaciona usuarios con talleres; la pertenencia al mismo taller
     * se garantiza porque las órdenes se atienden en un único taller y el técnico debe estar habilitado.
     * @param tecnicoId identificador del técnico
     * @return técnico habilitado
     */
    private UserAccount tecnicoHabilitado(Long tecnicoId) {
        UserAccount u = usuarios.findById(tecnicoId)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "No existe un usuario con ID " + tecnicoId));
        if (!u.isEnabled()) {
            throw new NegocioException(HttpStatus.CONFLICT, "El usuario " + u.getFullName() + " está deshabilitado.");
        }
        if (u.getRol() == null || !u.getRol().tiene(Permiso.ORDENES_DIAGNOSTICAR)) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "El usuario " + u.getFullName() + " no está habilitado como técnico de diagnóstico.");
        }
        return u;
    }

    /** Obtiene una orden existente.
     * @param id identificador solicitado
     * @return orden persistida
     */
    private OrdenReparacion obtener(Long id) {
        return ordenes.findById(id)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "No existe una orden con ID " + id));
    }

    /** Exige que la orden no esté finalizada ni cancelada.
     * @param orden orden evaluada
     * @param accion acción que se pretende realizar
     */
    private void exigirActiva(OrdenReparacion orden, String accion) {
        if (orden.getEstado().esFinal()) {
            throw new NegocioException(HttpStatus.CONFLICT,
                    "No se puede " + accion + ": la orden está " + orden.getEstado().getEtiqueta().toLowerCase() + ".");
        }
    }

    /** Determina si la recepción tiene los datos mínimos.
     * @param km kilometraje
     * @param nivel nivel de combustible
     * @param sintomas síntomas reportados
     * @return true cuando los tres datos están presentes
     */
    private static boolean esRecepcionCompleta(Integer km, NivelCombustible nivel, String sintomas) {
        return km != null && nivel != null && sintomas != null;
    }

    /** Restringe a los técnicos a sus propias órdenes.
     * @param email correo del usuario autenticado
     * @return identificador del técnico cuando debe limitarse; null cuando puede ver todas
     */
    private Long alcanceTecnico(String email) {
        UserAccount u = usuario(email);
        if (u == null || u.getRol() == null) return null;
        var permisos = u.getRol().getPermisos();
        boolean veTodas = permisos.contains(Permiso.ORDENES_ASIGNAR) || permisos.contains(Permiso.ORDENES_REGISTRAR)
                || permisos.contains(Permiso.ORDENES_ENVIAR_DIAGNOSTICO) || permisos.contains(Permiso.ORDENES_CANCELAR)
                || permisos.contains(Permiso.ORDENES_CERRAR);
        if (veTodas) return null;
        return permisos.contains(Permiso.ORDENES_DIAGNOSTICAR) ? u.getId() : null;
    }

    /** Verifica que el usuario pueda acceder a la orden (los técnicos solo a las suyas).
     * @param orden orden evaluada
     * @param email correo del usuario autenticado
     * @throws NegocioException 403 cuando el técnico no es el responsable
     */
    private void verificarAcceso(OrdenReparacion orden, String email) {
        Long alcance = alcanceTecnico(email);
        if (alcance == null) return;
        if (orden.getTecnico() == null || !alcance.equals(orden.getTecnico().getId())) {
            throw new NegocioException(HttpStatus.FORBIDDEN, "Solo puedes consultar las órdenes que tienes asignadas.");
        }
    }

    /** Carga la cuenta por correo.
     * @param email correo del usuario
     * @return cuenta encontrada o null
     */
    private UserAccount usuario(String email) {
        return email == null ? null : usuarios.findByEmail(email).orElse(null);
    }

    // ------------------------------------------------------------------ Bitácora, historial y folio

    /** Registra un evento de trazabilidad de la orden.
     * @param orden orden afectada
     * @param tipo tipo de evento
     * @param anterior estado previo; puede ser null
     * @param nuevo estado resultante; puede ser null
     * @param detalle descripción breve
     */
    private void registrarBitacora(OrdenReparacion orden, OrdenBitacora.Tipo tipo, String anterior, String nuevo, String detalle) {
        bitacora.save(new OrdenBitacora(orden, tipo, anterior, nuevo, detalle));
    }

    /** Añade el cierre al historial del vehículo con el nombre del cliente.
     * @param orden orden finalizada
     */
    private void registrarHistorialVehiculo(OrdenReparacion orden) {
        String clienteNombre = orden.getCliente() == null ? "Sin propietario" : orden.getCliente().getNombreCompleto();
        String tallerNombre = orden.getTaller() == null ? null : orden.getTaller().getNombre();
        historialVehiculos.save(new HistorialVehiculo(orden.getVehiculo(), orden.getVehiculo().getPlaca(),
                clienteNombre, tallerNombre, HistorialVehiculo.Tipo.ORDEN_CERRADA,
                "Orden " + orden.getFolio() + " cerrada · total " + moneda(orden.getTotal())
                        + " · PDF " + orden.getPdfPath()));
    }

    /** Genera un folio provisional único para la inserción inicial.
     * @return folio temporal no visible
     */
    private static String folioTemporal() {
        return "TMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    }

    /** Deriva el folio definitivo de la clave primaria, garantizando unicidad.
     * @param id identificador asignado
     * @return folio `OT-AAAA-NNNNNN`
     */
    private static String folioDesdeId(Long id) {
        return "OT-" + Year.now().getValue() + "-" + String.format("%06d", id);
    }

    private static String nombreArchivo(String original) {
        String limpio = Texto.limpiar(original);
        if (limpio == null) return null;
        return limpio.length() > 255 ? limpio.substring(0, 255) : limpio;
    }

    private static BigDecimal redondear(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private static String moneda(BigDecimal valor) {
        return valor == null ? "$0.00" : "$" + valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    // ------------------------------------------------------------------ Vistas

    /** Construye la vista resumida de una orden para listados.
     * @param o orden consultada
     * @return mapa con datos de cabecera
     */
    static Map<String, Object> vistaResumen(OrdenReparacion o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("folio", o.getFolio());
        m.put("estado", o.getEstado().name());
        m.put("estadoEtiqueta", o.getEstado().getEtiqueta());
        m.put("estadoFinal", o.getEstado().esFinal());
        m.put("clienteId", o.getCliente() == null ? null : o.getCliente().getId());
        m.put("cliente", o.getCliente() == null ? null : o.getCliente().getNombreCompleto());
        m.put("vehiculoId", o.getVehiculo() == null ? null : o.getVehiculo().getId());
        m.put("placa", o.getVehiculo() == null ? null : o.getVehiculo().getPlaca());
        m.put("vehiculo", o.getVehiculo() == null ? null
                : o.getVehiculo().getMarca() + " " + o.getVehiculo().getModelo() + " " + o.getVehiculo().getAnio());
        m.put("taller", o.getTaller() == null ? null : o.getTaller().getNombre());
        m.put("tecnicoId", o.getTecnico() == null ? null : o.getTecnico().getId());
        m.put("tecnico", o.getTecnico() == null ? null : o.getTecnico().getFullName());
        m.put("fechaEntrada", o.getFechaEntrada() == null ? null : o.getFechaEntrada().toString());
        m.put("recepcionCompleta", o.isRecepcionCompleta());
        m.put("total", o.getTotal());
        return m;
    }

    private Map<String, Object> vistaDetalle(OrdenReparacion o) {
        Map<String, Object> m = vistaResumen(o);
        m.put("fechaSalidaEstimada", o.getFechaSalidaEstimada() == null ? null : o.getFechaSalidaEstimada().toString());
        m.put("fechaSalidaReal", o.getFechaSalidaReal() == null ? null : o.getFechaSalidaReal().toString());
        m.put("kilometraje", o.getKilometraje());
        m.put("nivelCombustible", o.getNivelCombustible() == null ? null : o.getNivelCombustible().name());
        m.put("nivelCombustibleEtiqueta", o.getNivelCombustible() == null ? null : o.getNivelCombustible().getEtiqueta());
        m.put("sintomas", o.getSintomas());
        m.put("dictamen", o.getDictamen());
        m.put("manoObra", o.getManoObra());
        m.put("subtotal", o.getSubtotal());
        m.put("iva", o.getIva());
        m.put("firmaCliente", o.getFirmaCliente());
        m.put("firmaClienteImagen", o.getFirmaClienteImagen());
        m.put("firmaClienteEn", o.getFirmaClienteEn() == null ? null : o.getFirmaClienteEn().toString());
        m.put("firmaTaller", o.getFirmaTaller());
        m.put("firmaTallerImagen", o.getFirmaTallerImagen());
        m.put("firmaTallerEn", o.getFirmaTallerEn() == null ? null : o.getFirmaTallerEn().toString());
        m.put("pdfPath", o.getPdfPath());
        m.put("finalizadaEn", o.getFinalizadaEn() == null ? null : o.getFinalizadaEn().toString());
        m.put("canceladaEn", o.getCanceladaEn() == null ? null : o.getCanceladaEn().toString());
        m.put("canceladaPor", o.getCanceladaPor());
        m.put("motivoCancelacion", o.getMotivoCancelacion());
        m.put("asesor", o.getAsesor() == null ? null : o.getAsesor().getFullName());
        m.put("vehiculoDetalle", o.getVehiculo() == null ? null : Map.of(
                "marca", o.getVehiculo().getMarca(),
                "modelo", o.getVehiculo().getModelo(),
                "anio", o.getVehiculo().getAnio(),
                "color", o.getVehiculo().getColor() == null ? "" : o.getVehiculo().getColor(),
                "vin", o.getVehiculo().getVin() == null ? "" : o.getVehiculo().getVin(),
                "placa", o.getVehiculo().getPlaca()));
        m.put("clienteDetalle", o.getCliente() == null ? null : Map.of(
                "nombre", o.getCliente().getNombreCompleto(),
                "telefono", o.getCliente().getTelefono() == null ? "" : o.getCliente().getTelefono(),
                "email", o.getCliente().getEmail() == null ? "" : o.getCliente().getEmail()));
        m.put("refacciones", refacciones.findByOrdenIdOrderByIdAsc(o.getId()).stream()
                .map(OrdenService::vistaRefaccion).toList());
        m.put("evidencias", evidencias.findByOrdenIdOrderByIdAsc(o.getId()).stream()
                .map(OrdenService::vistaEvidencia).toList());
        m.put("asignaciones", asignaciones.findByOrdenIdOrderByIdAsc(o.getId()).stream()
                .map(OrdenService::vistaAsignacion).toList());
        m.put("bitacora", bitacora.findByOrdenIdOrderByCreatedAtAscIdAsc(o.getId()).stream()
                .map(OrdenService::vistaBitacora).toList());
        return m;
    }

    private static Map<String, Object> vistaRefaccion(OrdenRefaccion r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("cantidad", r.getCantidad());
        m.put("descripcion", r.getDescripcion());
        m.put("precioUnitario", r.getPrecioUnitario());
        m.put("importe", r.getImporte());
        return m;
    }

    static Map<String, Object> vistaEvidencia(OrdenEvidencia e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("tipo", e.getTipo().name());
        m.put("ruta", e.getRuta());
        m.put("nombreOriginal", e.getNombreOriginal());
        m.put("contentType", e.getContentType());
        m.put("tamanoBytes", e.getTamanoBytes());
        m.put("fecha", e.getCreatedAt() == null ? null : e.getCreatedAt().toString());
        m.put("por", e.getCreatedBy());
        return m;
    }

    private static Map<String, Object> vistaAsignacion(OrdenAsignacion a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("tipo", a.getTipo().name());
        m.put("tecnicoId", a.getTecnico().getId());
        m.put("tecnico", a.getTecnico().getFullName());
        m.put("tecnicoAnteriorId", a.getTecnicoAnterior() == null ? null : a.getTecnicoAnterior().getId());
        m.put("tecnicoAnterior", a.getTecnicoAnterior() == null ? null : a.getTecnicoAnterior().getFullName());
        m.put("motivo", a.getMotivo());
        m.put("fecha", a.getCreatedAt() == null ? null : a.getCreatedAt().toString());
        m.put("por", a.getCreatedBy());
        return m;
    }

    static Map<String, Object> vistaBitacora(OrdenBitacora b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("tipo", b.getTipo().name());
        m.put("estadoAnterior", b.getEstadoAnterior());
        m.put("estadoNuevo", b.getEstadoNuevo());
        m.put("detalle", b.getDetalle());
        m.put("fecha", b.getCreatedAt() == null ? null : b.getCreatedAt().toString());
        m.put("por", b.getCreatedBy());
        return m;
    }
}
