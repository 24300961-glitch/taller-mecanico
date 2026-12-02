package mx.tallermecanico.app.ordenes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cancelación de una orden en estado Recibida, con motivo obligatorio. */
public record CancelarRequest(

        @NotBlank(message = "Indica el motivo de la cancelación")
        @Size(min = 5, max = 500, message = "El motivo debe tener entre 5 y 500 caracteres")
        String motivo) {}
