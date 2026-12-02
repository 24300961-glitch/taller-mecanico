package mx.tallermecanico.app.ordenes;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;

/** Acceso a órdenes de reparación con filtros de listado y validación de bloqueo diario. */
public interface OrdenReparacionRepository extends JpaRepository<OrdenReparacion, Long> {

    /** Comprueba si el folio ya existe.
     * @param folio folio a validar
     * @return true si existe una orden con ese folio
     */
    boolean existsByFolio(String folio);

    /** Cuenta las órdenes activas del mismo cliente y vehículo dentro de un rango de fecha.
     * @param clienteId cliente propietario
     * @param vehiculoId vehículo atendido
     * @param estados estados considerados activos
     * @param inicio inicio del día
     * @param fin inicio del día siguiente
     * @return número de órdenes activas que bloquean un nuevo ingreso
     */
    @Query("select count(o) from OrdenReparacion o where o.cliente.id = :clienteId and o.vehiculo.id = :vehiculoId "
            + "and o.estado in :estados and o.fechaEntrada >= :inicio and o.fechaEntrada < :fin")
    long contarActivasDelDia(@Param("clienteId") Long clienteId, @Param("vehiculoId") Long vehiculoId,
                             @Param("estados") Collection<EstadoOrden> estados,
                             @Param("inicio") Instant inicio, @Param("fin") Instant fin);

    /** Lista órdenes aplicando filtros opcionales y el alcance por técnico.
     * @param estado filtro por estado; puede ser null
     * @param clienteId filtro por cliente; puede ser null
     * @param vehiculoId filtro por vehículo; puede ser null
     * @param tecnicoId alcance o filtro por técnico; puede ser null
     * @param texto filtro por folio, cliente o placa; puede ser null
     * @param pageable paginación y orden
     * @return página de órdenes coincidentes
     */
    @Query("""
            select o from OrdenReparacion o
            where (:estado is null or o.estado = :estado)
              and (:clienteId is null or o.cliente.id = :clienteId)
              and (:vehiculoId is null or o.vehiculo.id = :vehiculoId)
              and (:tecnicoId is null or o.tecnico.id = :tecnicoId)
              and (:texto is null
                   or lower(o.folio) like lower(concat('%', :texto, '%'))
                   or lower(concat(o.cliente.nombre, ' ', o.cliente.apellidos)) like lower(concat('%', :texto, '%'))
                   or lower(o.vehiculo.placa) like lower(concat('%', :texto, '%')))
            """)
    Page<OrdenReparacion> buscar(@Param("estado") EstadoOrden estado, @Param("clienteId") Long clienteId,
                                 @Param("vehiculoId") Long vehiculoId, @Param("tecnicoId") Long tecnicoId,
                                 @Param("texto") String texto, Pageable pageable);
}
