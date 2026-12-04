package mx.tallermecanico.app.ordenes;

import jakarta.persistence.*;
import mx.tallermecanico.app.auth.UserAccount;
import mx.tallermecanico.app.clientes.Cliente;
import mx.tallermecanico.app.taller.Taller;
import mx.tallermecanico.app.vehiculos.Vehiculo;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;

/** Orden de reparación (orden de trabajo).
 * Conserva folio, evidencia e historial: la cancelación nunca la elimina. */
@Entity
@Table(name = "ordenes_reparacion", indexes = {
        @Index(name = "idx_ordenes_estado", columnList = "estado"),
        @Index(name = "idx_ordenes_cliente", columnList = "cliente_id"),
        @Index(name = "idx_ordenes_vehiculo", columnList = "vehiculo_id"),
        @Index(name = "idx_ordenes_tecnico", columnList = "tecnico_id"),
        @Index(name = "idx_ordenes_fecha", columnList = "fecha_entrada")
})
@EntityListeners(AuditingEntityListener.class)
public class OrdenReparacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String folio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehiculo_id", nullable = false)
    private Vehiculo vehiculo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "taller_id", nullable = false)
    private Taller taller;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "asesor_id")
    private UserAccount asesor;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "tecnico_id")
    private UserAccount tecnico;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoOrden estado;

    @Column(nullable = false)
    private Instant fechaEntrada;

    private Instant fechaSalidaEstimada;
    private Instant fechaSalidaReal;
    private Integer kilometraje;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private NivelCombustible nivelCombustible;

    @Column(length = 1000)
    private String sintomas;

    @Column(nullable = false)
    private boolean recepcionCompleta;

    @Column(length = 2000)
    private String dictamen;

    @Column(precision = 12, scale = 2)
    private BigDecimal manoObra;

    @Column(precision = 12, scale = 2)
    private BigDecimal subtotal;

    @Column(precision = 12, scale = 2)
    private BigDecimal iva;

    @Column(precision = 12, scale = 2)
    private BigDecimal total;

    @Column(length = 500)
    private String firmaCliente;

    @Column(length = 500)
    private String firmaClienteImagen;

    private Instant firmaClienteEn;

    @Column(length = 500)
    private String firmaTaller;

    @Column(length = 500)
    private String firmaTallerImagen;

    private Instant firmaTallerEn;

    /** Nombre del administrador del sistema (para firma física en el PDF de cierre). */
    @Column(length = 500)
    private String nombreAdministrador;

    @Column(length = 500)
    private String pdfPath;

    private Instant finalizadaEn;
    private Instant canceladaEn;

    @Column(length = 190)
    private String canceladaPor;

    @Column(length = 500)
    private String motivoCancelacion;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @CreatedBy
    @Column(length = 190, updatable = false)
    private String createdBy;

    @LastModifiedBy
    @Column(length = 190)
    private String updatedBy;

    protected OrdenReparacion() {}

    /** Crea una orden en estado {@link EstadoOrden#RECIBIDA}.
     * @param folio folio único generado por el sistema
     * @param cliente propietario del vehículo
     * @param vehiculo vehículo atendido
     * @param taller taller interno que recibe el vehículo
     * @param asesor usuario que dio de alta la orden; puede ser null
     * @param fechaEntrada fecha y hora de entrada
     * @param kilometraje kilometraje al ingreso; puede ser null
     * @param nivelCombustible nivel de combustible; puede ser null
     * @param sintomas síntomas reportados; puede ser null
     * @param fechaSalidaEstimada salida estimada; puede ser null
     * @param recepcionCompleta indica si la recepción está completa
     */
    public OrdenReparacion(String folio, Cliente cliente, Vehiculo vehiculo, Taller taller, UserAccount asesor,
                           Instant fechaEntrada, Integer kilometraje, NivelCombustible nivelCombustible,
                           String sintomas, Instant fechaSalidaEstimada, boolean recepcionCompleta) {
        this.folio = folio;
        this.cliente = cliente;
        this.vehiculo = vehiculo;
        this.taller = taller;
        this.asesor = asesor;
        this.estado = EstadoOrden.RECIBIDA;
        this.fechaEntrada = fechaEntrada;
        this.kilometraje = kilometraje;
        this.nivelCombustible = nivelCombustible;
        this.sintomas = sintomas;
        this.fechaSalidaEstimada = fechaSalidaEstimada;
        this.recepcionCompleta = recepcionCompleta;
    }

    public Long getId() { return id; }
    public String getFolio() { return folio; }
    public Cliente getCliente() { return cliente; }
    public Vehiculo getVehiculo() { return vehiculo; }
    public Taller getTaller() { return taller; }
    public UserAccount getAsesor() { return asesor; }
    public UserAccount getTecnico() { return tecnico; }
    public EstadoOrden getEstado() { return estado; }
    public Instant getFechaEntrada() { return fechaEntrada; }
    public Instant getFechaSalidaEstimada() { return fechaSalidaEstimada; }
    public Instant getFechaSalidaReal() { return fechaSalidaReal; }
    public Integer getKilometraje() { return kilometraje; }
    public NivelCombustible getNivelCombustible() { return nivelCombustible; }
    public String getSintomas() { return sintomas; }
    public boolean isRecepcionCompleta() { return recepcionCompleta; }
    public String getDictamen() { return dictamen; }
    public BigDecimal getManoObra() { return manoObra; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getIva() { return iva; }
    public BigDecimal getTotal() { return total; }
    public String getFirmaCliente() { return firmaCliente; }
    public String getFirmaClienteImagen() { return firmaClienteImagen; }
    public Instant getFirmaClienteEn() { return firmaClienteEn; }
    public String getFirmaTaller() { return firmaTaller; }
    public String getFirmaTallerImagen() { return firmaTallerImagen; }
    public Instant getFirmaTallerEn() { return firmaTallerEn; }
    public String getNombreAdministrador() { return nombreAdministrador; }
    public void setNombreAdministrador(String nombreAdministrador) { this.nombreAdministrador = nombreAdministrador; }
    public String getPdfPath() { return pdfPath; }
    public Instant getFinalizadaEn() { return finalizadaEn; }
    public Instant getCanceladaEn() { return canceladaEn; }
    public String getCanceladaPor() { return canceladaPor; }
    public String getMotivoCancelacion() { return motivoCancelacion; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getCreatedBy() { return createdBy; }
    public String getUpdatedBy() { return updatedBy; }

    public void setFolio(String folio) { this.folio = folio; }

    /** Cambia el responsable técnico vigente.
     * @param tecnico técnico habilitado asignado
     */
    public void asignarTecnico(UserAccount tecnico) { this.tecnico = tecnico; }

    /** Actualiza los datos operativos capturados durante la recepción o la revisión.
     * @param kilometraje kilometraje corregido; puede ser null
     * @param nivelCombustible nivel de combustible; puede ser null
     * @param sintomas síntomas reportados; puede ser null
     * @param fechaSalidaEstimada salida estimada; puede ser null
     * @param fechaSalidaReal salida real; puede ser null
     * @param recepcionCompleta indica si la recepción está completa
     */
    public void actualizarOperativos(Integer kilometraje, NivelCombustible nivelCombustible, String sintomas,
                                     Instant fechaSalidaEstimada, Instant fechaSalidaReal, boolean recepcionCompleta) {
        this.kilometraje = kilometraje;
        this.nivelCombustible = nivelCombustible;
        this.sintomas = sintomas;
        this.fechaSalidaEstimada = fechaSalidaEstimada;
        this.fechaSalidaReal = fechaSalidaReal;
        this.recepcionCompleta = recepcionCompleta;
    }

    /** Registra el dictamen técnico y los importes calculados.
     * @param dictamen texto del dictamen
     * @param manoObra importe de mano de obra
     * @param subtotal suma de refacciones y mano de obra
     * @param iva impuesto calculado
     * @param total importe final con IVA
     */
    public void registrarDictamen(String dictamen, BigDecimal manoObra, BigDecimal subtotal, BigDecimal iva, BigDecimal total) {
        this.dictamen = dictamen;
        this.manoObra = manoObra;
        this.subtotal = subtotal;
        this.iva = iva;
        this.total = total;
    }

    /** Registra las firmas del cliente y del taller con su sello de tiempo exacto.
     * Debe invocarse antes de generar el PDF y de {@link #finalizar(String, Instant)}.
     * @param firmaCliente nombre impreso del cliente
     * @param firmaClienteImagen ruta pública de la imagen de la firma del cliente
     * @param firmaClienteEn momento exacto de la firma del cliente
     * @param firmaTaller nombre impreso del representante del taller
     * @param firmaTallerImagen ruta pública de la imagen de la firma del taller
     * @param firmaTallerEn momento exacto de la firma del taller
     */
    public void registrarFirmas(String firmaCliente, String firmaClienteImagen, Instant firmaClienteEn,
                                String firmaTaller, String firmaTallerImagen, Instant firmaTallerEn) {
        this.firmaCliente = firmaCliente;
        this.firmaClienteImagen = firmaClienteImagen;
        this.firmaClienteEn = firmaClienteEn;
        this.firmaTaller = firmaTaller;
        this.firmaTallerImagen = firmaTallerImagen;
        this.firmaTallerEn = firmaTallerEn;
    }

    /** Marca la orden como finalizada tras generar el PDF de cierre.
     * @param pdfPath ruta del PDF generado e inmutable
     * @param cuando momento del cierre
     */
    public void finalizar(String pdfPath, Instant cuando) {
        this.pdfPath = pdfPath;
        this.finalizadaEn = cuando;
        this.estado = EstadoOrden.FINALIZADA;
    }

    /** Cancela la orden conservando todos sus registros.
     * @param motivo motivo obligatorio
     * @param por usuario que cancela
     * @param cuando momento de la cancelación
     */
    public void cancelar(String motivo, String por, Instant cuando) {
        this.motivoCancelacion = motivo;
        this.canceladaPor = por;
        this.canceladaEn = cuando;
        this.estado = EstadoOrden.CANCELADA;
    }

    /** Cambia el estado de la orden.
     * @param estado nuevo estado
     */
    public void cambiarEstado(EstadoOrden estado) { this.estado = estado; }

    /** Marca si la recepción está completa.
     * @param completa true cuando no falta ningún dato obligatorio de recepción
     */
    public void marcarRecepcion(boolean completa) { this.recepcionCompleta = completa; }

    /** Guarda la ruta del PDF generado durante el cierre.
     * @param pdfPath ruta pública del PDF
     */
    public void asignarPdf(String pdfPath) { this.pdfPath = pdfPath; }
}
