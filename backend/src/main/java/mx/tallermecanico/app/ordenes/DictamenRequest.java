package mx.tallermecanico.app.ordenes;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Dictamen técnico con el desglose dinámico de refacciones y mano de obra. */
public record DictamenRequest(

        @NotBlank(message = "El dictamen técnico es obligatorio")
        @Size(max = 2000, message = "El dictamen no debe exceder 2000 caracteres")
        String dictamen,

        @DecimalMin(value = "0.00", message = "La mano de obra no puede ser negativa")
        @Digits(integer = 10, fraction = 2, message = "La mano de obra debe tener hasta 2 decimales")
        BigDecimal manoObra,

        @Valid
        List<RefaccionRequest> refacciones) {

    /** Renglón de refacción capturado por el técnico. */
    public record RefaccionRequest(

            @NotNull(message = "Indica la cantidad")
            @Min(value = 1, message = "La cantidad debe ser al menos 1")
            Integer cantidad,

            @NotBlank(message = "Describe la refacción")
            @Size(max = 250, message = "La descripción no debe exceder 250 caracteres")
            String descripcion,

            @NotNull(message = "Indica el precio unitario")
            @DecimalMin(value = "0.00", message = "El precio unitario no puede ser negativo")
            @Digits(integer = 10, fraction = 2, message = "El precio unitario debe tener hasta 2 decimales")
            BigDecimal precioUnitario) {}
}
