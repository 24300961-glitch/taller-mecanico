package mx.tallermecanico.app.ordenes;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Alta de una orden de reparación en recepción. */
public record OrdenRequest(

        @NotNull(message = "Selecciona el cliente")
        Long clienteId,

        @NotNull(message = "Selecciona el vehículo")
        Long vehiculoId,

        /* Taller que recibe el vehículo; si se omite se toma el taller asignado al vehículo. */
        Long tallerId,

        /* Fecha y hora de entrada; si se omite se registra el momento actual. */
        Instant fechaEntrada,

        Instant fechaSalidaEstimada,

        @Min(value = 0, message = "El kilometraje no puede ser negativo")
        Integer kilometraje,

        NivelCombustible nivelCombustible,

        @Size(max = 1000, message = "Los síntomas no deben exceder 1000 caracteres")
        String sintomas) {}
