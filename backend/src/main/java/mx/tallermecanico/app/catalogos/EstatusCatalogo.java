package mx.tallermecanico.app.catalogos;

import jakarta.persistence.*;

/** Estatus global disponible para talleres y otros catálogos del sistema. */
@Entity
@Table(name = "catalogo_estatus",
        uniqueConstraints = @UniqueConstraint(name = "uk_catalogo_estatus_clave", columnNames = "clave"))
public class EstatusCatalogo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String clave;

    @Column(nullable = false, length = 60)
    private String nombre;

    @Column(length = 160)
    private String descripcion;

    @Column(nullable = false)
    private int orden;

    @Column(nullable = false)
    private boolean activo = true;

    protected EstatusCatalogo() {}

    /** Crea una entrada del catálogo global.
     * @param clave clave única del estatus
     * @param nombre nombre visible
     * @param descripcion descripción breve; puede ser null
     * @param orden posición de presentación
     */
    public EstatusCatalogo(String clave, String nombre, String descripcion, int orden) {
        this.clave = clave;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.orden = orden;
    }

    public Long getId() { return id; }
    public String getClave() { return clave; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public int getOrden() { return orden; }
    public boolean isActivo() { return activo; }
}
