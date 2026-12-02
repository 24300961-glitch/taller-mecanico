package mx.tallermecanico.app.ordenes;

/** Nivel de combustible capturado al ingreso del vehículo. */
public enum NivelCombustible {

    VACIO("Vacío"),
    CUARTO("1/4"),
    MEDIO("1/2"),
    TRES_CUARTOS("3/4"),
    LLENO("Lleno");

    private final String etiqueta;

    NivelCombustible(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto visible en español.
     * @return etiqueta del nivel
     */
    public String getEtiqueta() {
        return etiqueta;
    }
}
