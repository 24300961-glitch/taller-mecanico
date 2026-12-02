package mx.tallermecanico.app.clientes;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import mx.tallermecanico.app.vehiculos.Vehiculo;
import mx.tallermecanico.app.vehiculos.VehiculoController;
import mx.tallermecanico.app.vehiculos.VehiculoService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Asocia y desvincula vehículos desde la ficha de un cliente. */
@RestController
@RequestMapping("/api/clientes/{clienteId}/vehiculos")
@PreAuthorize("hasAnyAuthority('CLIENTES_EDITAR','VEHICULOS_EDITAR')")
public class ClienteVehiculoController {

    private final VehiculoService service;

    /** Construye el controlador de asociaciones cliente-vehículo.
     * @param service reglas de vehículos y asociaciones
     */
    public ClienteVehiculoController(VehiculoService service) {
        this.service = service;
    }

    /** Datos para asociar un vehículo existente.
     * @param vehiculoId vehículo seleccionado
     * @param motivo motivo opcional de la asociación
     */
    public record AsociarRequest(
            @NotNull(message = "Selecciona un vehículo") Long vehiculoId,
            @Size(max = 250, message = "El motivo no debe exceder 250 caracteres") String motivo) {}

    /** Lista los vehículos asociados al cliente.
     * @param clienteId identificador del cliente
     * @return vehículos del cliente con sus datos de taller
     */
    @GetMapping
    public List<Map<String, Object>> listar(@PathVariable Long clienteId) {
        return service.deCliente(clienteId).stream().map(VehiculoController::vista).toList();
    }

    /** Obtiene un vehículo asociado al cliente.
     * @param clienteId cliente consultado
     * @param vehiculoId vehículo asociado
     * @return vehículo asociado
     */
    @GetMapping("/{vehiculoId}")
    public Map<String, Object> obtener(@PathVariable Long clienteId, @PathVariable Long vehiculoId) {
        return VehiculoController.vista(service.deCliente(clienteId, vehiculoId));
    }

    /** Asocia un vehículo sin propietario al cliente.
     * @param clienteId cliente que será propietario
     * @param r vehículo y motivo opcional
     * @return vehículo asociado y mensaje de confirmación
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> asociar(@PathVariable Long clienteId, @Valid @RequestBody AsociarRequest r) {
        Vehiculo v = service.asociar(clienteId, r.vehiculoId(), r.motivo());
        Map<String, Object> m = VehiculoController.vista(v);
        m.put("message", "Vehículo con placa " + v.getPlaca() + " asociado al cliente.");
        return m;
    }

    /** Desvincula un vehículo del cliente sin borrarlo ni desactivarlo.
     * @param clienteId cliente del que se desvincula
     * @param vehiculoId vehículo a desvincular
     * @param motivo motivo opcional de la desvinculación
     * @return vehículo sin propietario y mensaje de confirmación
     */
    @DeleteMapping("/{vehiculoId}")
    public Map<String, Object> desvincular(@PathVariable Long clienteId, @PathVariable Long vehiculoId,
                                           @RequestParam(required = false) String motivo) {
        Vehiculo v = service.desvincular(clienteId, vehiculoId, motivo);
        Map<String, Object> m = VehiculoController.vista(v);
        m.put("message", "Vehículo con placa " + v.getPlaca() + " desvinculado del cliente.");
        return m;
    }
}
