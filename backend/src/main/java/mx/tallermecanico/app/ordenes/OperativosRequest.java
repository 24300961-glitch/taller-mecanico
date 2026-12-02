package mx.tallermecanico.app.ordenes;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Corrección de los datos operativos de la orden durante la recepción o la revisión técnica. */
public record OperativosRequest(

        @Min(value = 0, message = "El kilometraje no puede ser negativo")
        Integer kilometraje,

        NivelCombustible nivelCombustible,

        @Size(max = 1000, message = "Los síntomas no deben exceder 1000 caracteres")
        String sintomas,

        Instant fechaSalidaEstimada,

        Instant fechaSalidaReal) {}
