package mx.tallermecanico.app.seguridad;

public enum Permiso {
    USUARIOS_CONSULTAR("Consultar usuarios"),
    USUARIOS_EDITAR("Editar datos de usuarios"),
    USUARIOS_SUSPENDER("Suspender y reactivar usuarios"),
    ROLES_CREAR("Crear roles"),
    ROLES_ASIGNAR("Asignar roles a usuarios"),
    CLIENTES_CONSULTAR("Consultar clientes"),
    CLIENTES_REGISTRAR("Registrar clientes"),
    CLIENTES_EDITAR("Editar y corregir clientes"),
    CLIENTES_DESACTIVAR("Desactivar y reactivar clientes"),
    VEHICULOS_CONSULTAR("Consultar vehículos"),
    VEHICULOS_REGISTRAR("Registrar vehículos"),
    VEHICULOS_EDITAR("Editar y corregir vehículos"),
    VEHICULOS_DESACTIVAR("Desactivar y reactivar vehículos"),
    ORDENES_CONSULTAR("Consultar órdenes de reparación"),
    ORDENES_REGISTRAR("Dar de alta órdenes de reparación"),
    ORDENES_EDITAR("Corregir datos operativos de la orden"),
    ORDENES_ASIGNAR("Asignar y reasignar responsables técnicos"),
    ORDENES_EVIDENCIA("Adjuntar evidencia de la orden"),
    ORDENES_DIAGNOSTICAR("Registrar dictamen técnico y refacciones"),
    ORDENES_ENVIAR_DIAGNOSTICO("Confirmar la entrega interna a diagnóstico"),
    ORDENES_CERRAR("Capturar firmas y generar el cierre en PDF"),
    ORDENES_CANCELAR("Cancelar órdenes de reparación");

    private final String descripcion;

    Permiso(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getDescripcion() {
        return descripcion;
    }
}
