package mx.tallermecanico.app.ordenes;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Asignación o reasignación del responsable técnico de la orden. */
public record AsignarRequest(

        @NotNull(message = "Selecciona el técnico responsable")
        Long tecnicoId,

        /* Obligatorio cuando la orden ya tenía un técnico distinto (reasignación). */
        @Size(max = 500, message = "El motivo no debe exceder 500 caracteres")
        String motivo) {}
