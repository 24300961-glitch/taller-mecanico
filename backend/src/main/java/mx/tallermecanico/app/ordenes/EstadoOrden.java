package mx.tallermecanico.app.ordenes;

/** Estados del ciclo de vida de una orden de reparación. */
public enum EstadoOrden {

    RECIBIDA("Recibida"),
    PENDIENTE_DIAGNOSTICO("Pendiente de diagnóstico"),
    DIAGNOSTICADA("Diagnosticada"),
    FINALIZADA("Finalizada"),
    CANCELADA("Cancelada");

    private final String etiqueta;

    EstadoOrden(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto visible en español.
     * @return etiqueta del estado
     */
    public String getEtiqueta() {
        return etiqueta;
    }

    /** Indica si el estado cierra el ciclo operativo de la orden.
     * @return true si está finalizada o cancelada
     */
    public boolean esFinal() {
        return this == FINALIZADA || this == CANCELADA;
    }

    /** Indica si la orden sigue activa y, por tanto, bloquea el ingreso diario.
     * @return true mientras la orden no esté finalizada ni cancelada
     */
    public boolean esActiva() {
        return !esFinal();
    }
}
