package mx.tallermecanico.app.ordenes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Confirmación de cierre con las firmas del cliente y del representante del taller/administrador.
 * Cada firma adjunta la imagen (canvas de firma digital o autógrafa escaneada) en formato
 * data URL/base64; el nombre impreso es opcional y, si se omite, se usa el del cliente o del taller.
 * El PDF de cierre incluye los nombres impresos con espacios en blanco para firma física posterior.
 */
public record CierreRequest(

        @Size(max = 500, message = "El nombre del cliente no debe exceder 500 caracteres")
        String firmaCliente,

        @NotBlank(message = "Captura la firma del cliente")
        String firmaClienteImagen,

        @Size(max = 500, message = "El nombre del representante del taller no debe exceder 500 caracteres")
        String firmaTaller,

        @NotBlank(message = "Captura la firma del representante del taller")
        String firmaTallerImagen,

        @Size(max = 500, message = "El nombre del administrador no debe exceder 500 caracteres")
        String nombreAdministrador) {}
