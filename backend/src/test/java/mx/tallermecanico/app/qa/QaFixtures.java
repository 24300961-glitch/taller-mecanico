package mx.tallermecanico.app.qa;

import mx.tallermecanico.app.auth.UserAccount;
import mx.tallermecanico.app.clientes.Cliente;
import mx.tallermecanico.app.clientes.ClienteRequest;
import mx.tallermecanico.app.clientes.DatosCliente;
import mx.tallermecanico.app.seguridad.Permiso;
import mx.tallermecanico.app.seguridad.Rol;
import mx.tallermecanico.app.taller.DatosTaller;
import mx.tallermecanico.app.taller.Taller;
import mx.tallermecanico.app.taller.TallerRequest;
import mx.tallermecanico.app.vehiculos.DatosVehiculo;
import mx.tallermecanico.app.vehiculos.HistorialVehiculo;
import mx.tallermecanico.app.vehiculos.Vehiculo;
import mx.tallermecanico.app.vehiculos.VehiculoRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

/** Datos de apoyo para las pruebas: entidades y DTO válidos sin tocar la base de datos. */
public final class QaFixtures {

    private QaFixtures() {}

    public static DatosCliente datosCliente(String email) {
        return new DatosCliente("ana", "lopez", "garcia", "5512345678", null, null, null, null, null,
                email, null, null, "calle 1", "12", "centro", "01000", "alvaro obregon", "ciudad de mexico");
    }

    public static Cliente cliente(Long id, String email) {
        Cliente c = new Cliente(datosCliente(email));
        ReflectionTestUtils.setField(c, "id", id);
        return c;
    }

    public static Cliente clienteInactivo(Long id, String email) {
        Cliente c = cliente(id, email);
        c.desactivar("Cliente moroso", "qa");
        return c;
    }

    public static ClienteRequest requestCliente(String email) {
        return new ClienteRequest("Ana", "Lopez", "Garcia", "55 1234 5678", null, null, null, null, null,
                email, null, null, "Calle 1", "12", "Centro", "01000", "Alvaro Obregon", "Ciudad de Mexico",
                false, List.of(1L));
    }

    public static Rol rol(Long id, String nombre, Permiso... permisos) {
        Rol r = new Rol(nombre);
        if (permisos.length > 0) {
            r.otorgar(new LinkedHashSet<>(Arrays.asList(permisos)));
        }
        ReflectionTestUtils.setField(r, "id", id);
        return r;
    }

    public static UserAccount usuario(Long id, String email, Rol rol, boolean enabled) {
        UserAccount u = new UserAccount(email, "Usuario QA", "hash", rol);
        u.setEnabled(enabled);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    public static Taller taller(Long id, String nombre, boolean activo) {
        Taller t = new Taller(nombre, activo);
        ReflectionTestUtils.setField(t, "id", id);
        return t;
    }

    public static DatosTaller datosTaller() {
        return new DatosTaller("taller centro", "ABC010101AB1", "taller@correo.mx", "5512345678",
                "calle 1", "12", "centro", "01000", "alvaro obregon", "ciudad de mexico", true);
    }

    public static TallerRequest requestTaller() {
        return new TallerRequest("Taller Centro", "ABC010101AB1", "taller@correo.mx", "5512345678",
                "Calle 1", "12", "Centro", "01000", "Alvaro Obregon", "Ciudad de Mexico", true);
    }

    public static DatosVehiculo datosVehiculo(String placa) {
        return new DatosVehiculo("Toyota", "Corolla", 2020, placa, "1HGCM82633A004352", "Rojo", "LE", 45000, null);
    }

    public static Vehiculo vehiculo(Long id, Cliente cliente, Taller taller, String placa) {
        Vehiculo v = new Vehiculo(cliente, taller, datosVehiculo(placa));
        ReflectionTestUtils.setField(v, "id", id);
        return v;
    }

    public static VehiculoRequest requestVehiculo(Long clienteId, Long tallerId) {
        return new VehiculoRequest(clienteId, tallerId, "Toyota", "Corolla", 2020, "LE", 45000,
                "ABC-1234", "1HGCM82633A004352", "Rojo", null);
    }

    public static HistorialVehiculo historial(Vehiculo vehiculo) {
        return new HistorialVehiculo(vehiculo, vehiculo.getPlaca(), vehiculo.getCliente().getNombreCompleto(),
                vehiculo.getTaller() == null ? null : vehiculo.getTaller().getNombre(),
                HistorialVehiculo.Tipo.REGISTRO, "Alta de vehículo");
    }
}
