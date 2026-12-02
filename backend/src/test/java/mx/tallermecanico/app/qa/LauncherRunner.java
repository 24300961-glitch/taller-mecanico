package mx.tallermecanico.app.qa;

import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;
import org.junit.platform.engine.DiscoverySelector;
import org.junit.platform.engine.discovery.DiscoverySelectors;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Ejecuta un listado de clases de prueba con JUnit Platform y resume el resultado. */
public class LauncherRunner {

    public static void main(String[] args) {
        List<String> nombresClase = new ArrayList<>();
        int indiceInicio = 0;
        if (args.length > 0 && args[0].startsWith("@")) {
            Path lista = Path.of(args[0].substring(1));
            try {
                for (String linea : Files.readAllLines(lista)) {
                    String l = linea.trim();
                    if (!l.isEmpty()) nombresClase.add(l);
                }
            } catch (Exception ex) {
                System.out.println("No se pudo leer el archivo de clases: " + lista);
                System.exit(2);
            }
            indiceInicio = 1;
        } else {
            if (args.length == 0) {
                System.out.println("Uso: LauncherRunner <ClaseTestCompleta> ...");
                System.exit(2);
            }
            for (String a : args) nombresClase.add(a);
        }
        Launcher launcher = LauncherFactory.create();
        SummaryGeneratingListener listener = new SummaryGeneratingListener();
        List<DiscoverySelector> selectores = new ArrayList<>();
        for (String nombreClase : nombresClase) {
            try {
                Class<?> clazz = Class.forName(nombreClase);
                selectores.add(DiscoverySelectors.selectClass(clazz));
            } catch (ClassNotFoundException ex) {
                System.out.println("No se encontr� la clase: " + nombreClase);
            }
        }
        if (selectores.isEmpty()) {
            System.out.println("No hay clases v�lidas para ejecutar.");
            System.exit(2);
        }
        LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request()
                .selectors(selectores.toArray(new DiscoverySelector[0]))
                .build();
        launcher.execute(request, listener);
        TestExecutionSummary resumen = listener.getSummary();
        resumen.printTo(new PrintWriter(System.out));
        resumen.printFailuresTo(new PrintWriter(System.out));
        System.out.printf("RESULTADO: tests=%d aprobados=%d fallos=%d errores=%d omitidos=%d%n",
                resumen.getTestsStartedCount(), resumen.getTestsSucceededCount(),
                resumen.getTestsFailedCount(), resumen.getTestsAbortedCount(),
                resumen.getTestsSkippedCount());
        System.exit((resumen.getTestsFailedCount() == 0 && resumen.getTestsAbortedCount() == 0) ? 0 : 1);
    }
}
