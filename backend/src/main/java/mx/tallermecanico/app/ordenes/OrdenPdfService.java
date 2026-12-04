package mx.tallermecanico.app.ordenes;

import mx.tallermecanico.app.error.NegocioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

/** Genera el PDF formal de cierre de una orden con costos, IVA, evidencia fotográfica y firmas estampadas.
 * <p>El documento se construye con un escritor PDF mínimo propio (tipo 1 / Helvetica, sin dependencias
 * externas) e incrusta las firmas y las fotografías de evidencia como imágenes JPEG (filtro DCTDecode).
 * Se guarda fuera de MySQL, en la subcarpeta {@code cierres} del almacenamiento de órdenes, quedando
 * inmutable en el historial del vehículo junto con sus fotografías asociadas.
 */
@Component
public class OrdenPdfService {
    private static final Logger log = LoggerFactory.getLogger(OrdenPdfService.class);
    private static final String RUTA_PUBLICA = "/storage/ordenes/cierres/";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int ANCHO_MINIATURA = 700;

    private final Path storage;
    private final OrdenFirmaStorage firmas;
    private final OrdenEvidenciaStorage evidencia;

    /** Inicializa la carpeta de PDFs de cierre.
     * @param storage raíz configurable de almacenamiento de órdenes
     * @param firmas almacenamiento de firmas para leer las imágenes estampadas
     * @param evidencia almacenamiento de evidencia para leer las fotografías del folio
     */
    public OrdenPdfService(@Value("${app.ordenes.storage:storage/ordenes}") String storage, OrdenFirmaStorage firmas,
                           OrdenEvidenciaStorage evidencia) {
        this.storage = Path.of(storage).toAbsolutePath().normalize().resolve("cierres");
        this.firmas = firmas;
        this.evidencia = evidencia;
    }

    /** Construye el PDF de cierre de una orden diagnósticada.
     * @param orden orden a documentar
     * @param refacciones renglones de refacción del dictamen
     * @param evidencias fotografías de evidencia vinculadas al folio; puede ser null o vacía
     * @return ruta pública `/storage/ordenes/cierres/&lt;folio&gt;.pdf`
     * @throws NegocioException si el PDF no puede escribirse
     */
    public String generar(OrdenReparacion orden, List<OrdenRefaccion> refacciones, List<OrdenEvidencia> evidencias) {
        String nombre = archivo(orden.getFolio());
        Path destino = storage.resolve(nombre).normalize();
        if (!destino.startsWith(storage)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La ruta del PDF no es válida.");
        }
        try {
            Files.createDirectories(storage);
            byte[] pdf = documento(orden, refacciones, evidencias);
            Files.write(destino, pdf, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            return RUTA_PUBLICA + nombre;
        } catch (IOException ex) {
            log.error("[Órdenes] No se pudo generar el PDF de la orden {}", orden.getFolio(), ex);
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo generar el PDF de cierre de la orden.");
        }
    }

    /** Resuelve un PDF de cierre guardado para su descarga controlada.
     * @param archivo nombre del archivo `&lt;folio&gt;.pdf`
     * @return ruta absoluta del archivo o null si el nombre no es válido
     */
    public Path recurso(String archivo) {
        if (archivo == null || !archivo.matches("^[A-Za-z0-9-]+\\.pdf$")) return null;
        Path candidate = storage.resolve(archivo).normalize();
        if (!candidate.startsWith(storage)) return null;
        return candidate;
    }

    /** Compone el documento completo de la orden.
     * @param orden orden documentada
     * @param refacciones refacciones del dictamen
     * @param evidencias fotografías de evidencia del folio; puede ser null
     * @return bytes del PDF listo para escribir en disco
     */
    private byte[] documento(OrdenReparacion orden, List<OrdenRefaccion> refacciones, List<OrdenEvidencia> evidencias) {
        Lienzo doc = new Lienzo();
        doc.titulo("Orden de reparación");
        doc.centrado("Folio: " + orden.getFolio() + "   ·   Estado: " + orden.getEstado().getEtiqueta()
                + "   ·   Entrada: " + fecha(orden.getFechaEntrada()), false, 9);
        doc.espacio(8);

        doc.linea("Taller: " + texto(orden.getTaller() == null ? null : orden.getTaller().getNombre()), false, 10);
        doc.linea("Asesor: " + texto(orden.getAsesor() == null ? null : orden.getAsesor().getFullName())
                + "   ·   Técnico: " + texto(orden.getTecnico() == null ? null : orden.getTecnico().getFullName()), false, 10);

        doc.seccion("Cliente");
        doc.linea("Nombre: " + texto(orden.getCliente() == null ? null : orden.getCliente().getNombreCompleto()), false, 10);
        doc.linea("Teléfono: " + texto(orden.getCliente() == null ? null : orden.getCliente().getTelefono())
                + "   ·   Correo: " + texto(orden.getCliente() == null ? null : orden.getCliente().getEmail()), false, 10);

        doc.seccion("Vehículo");
        if (orden.getVehiculo() != null) {
            var v = orden.getVehiculo();
            doc.linea("Marca / Modelo: " + v.getMarca() + " " + v.getModelo() + " " + v.getAnio()
                    + "   ·   Color: " + texto(v.getColor()), false, 10);
            doc.linea("VIN / Serie: " + texto(v.getVin()) + "   ·   Placas: " + texto(v.getPlaca()), false, 10);
        }
        doc.linea("Kilometraje: " + texto(orden.getKilometraje()) + "   ·   Combustible: "
                + (orden.getNivelCombustible() == null ? "—" : orden.getNivelCombustible().getEtiqueta()), false, 10);
        doc.linea("Síntomas reportados: " + texto(orden.getSintomas()), false, 10);

        doc.seccion("Dictamen técnico");
        doc.linea(texto(orden.getDictamen()), false, 10);

        doc.seccion("Evidencia fotográfica vinculada al folio");
        List<Lienzo.Foto> fotos = miniaturas(evidencias);
        if (fotos.isEmpty()) {
            doc.linea("Sin evidencia fotográfica registrada.", false, 9);
        } else {
            doc.linea("Fotografías de ingreso y diagnóstico asociadas a la orden " + orden.getFolio() + ".", false, 9);
            doc.fotos(fotos);
        }

        doc.seccion("Refacciones y mano de obra");
        doc.tablaRefacciones(refacciones);
        doc.totales(orden);

        doc.seccion("Confirmación y firmas");
        doc.linea("Documento emitido el " + fecha(orden.getFirmaClienteEn())
                + ". Las firmas siguientes validan el trabajo realizado y los importes totales.", false, 9);
        doc.firmas(texto(orden.getFirmaCliente()), leerFirma(orden.getFirmaClienteImagen()), fecha(orden.getFirmaClienteEn()),
                texto(orden.getFirmaTaller()), leerFirma(orden.getFirmaTallerImagen()), fecha(orden.getFirmaTallerEn()),
                texto(orden.getNombreAdministrador()));
        return doc.pdf();
    }

    private byte[] leerFirma(String rutaPublica) {
        return firmas.leer(rutaPublica);
    }

    /** Convierte cada evidencia legible en una miniatura JPEG para incrustarla en el PDF.
     * Los formatos que ImageIO no puede decodificar (p. ej. WebP) se omiten.
     * @param evidencias fotografías del folio; puede ser null
     * @return miniaturas listas para dibujar, en orden de captura
     */
    private List<Lienzo.Foto> miniaturas(List<OrdenEvidencia> evidencias) {
        List<Lienzo.Foto> fotos = new ArrayList<>();
        if (evidencias == null) return fotos;
        for (OrdenEvidencia ev : evidencias) {
            byte[] original = evidencia.leer(ev.getRuta());
            Mini mini = original == null ? null : miniatura(original);
            if (mini == null) {
                log.warn("[Órdenes] Evidencia {} no incrustable en el PDF.", ev.getRuta());
                continue;
            }
            String pie = ev.getTipo().name() + " · " + fecha(ev.getCreatedAt());
            fotos.add(new Lienzo.Foto(mini.bytes(), mini.ancho(), mini.alto(), pie));
        }
        return fotos;
    }

    /** Reduce una imagen a una miniatura JPEG (máx. 700 px de ancho) sobre fondo blanco.
     * @param original bytes de la imagen original (JPG, PNG u otro formato soportado)
     * @return miniatura JPEG o null si no puede decodificarse
     */
    private static Mini miniatura(byte[] original) {
        try {
            BufferedImage origen = ImageIO.read(new ByteArrayInputStream(original));
            if (origen == null) return null;
            double escala = origen.getWidth() <= ANCHO_MINIATURA
                    ? 1.0 : (double) ANCHO_MINIATURA / origen.getWidth();
            int ancho = Math.max(1, (int) Math.round(origen.getWidth() * escala));
            int alto = Math.max(1, (int) Math.round(origen.getHeight() * escala));
            BufferedImage salida = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = salida.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, ancho, alto);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(origen, 0, 0, ancho, alto, null);
            g.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            return ImageIO.write(salida, "jpg", out) ? new Mini(out.toByteArray(), ancho, alto) : null;
        } catch (IOException e) {
            log.warn("[Órdenes] No se pudo convertir la evidencia para el PDF: {}", e.getMessage());
            return null;
        }
    }

    /** Miniatura JPEG con sus dimensiones. */
    private record Mini(byte[] bytes, int ancho, int alto) {}

    private static String texto(Object valor) {
        return valor == null || String.valueOf(valor).isBlank() ? "—" : String.valueOf(valor);
    }

    private static String moneda(BigDecimal valor) {
        if (valor == null) return "$0.00";
        return "$" + valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String fecha(Instant instante) {
        return instante == null ? "—" : FECHA.withZone(ZoneId.systemDefault()).format(instante);
    }

    private static String archivo(String folio) {
        String limpio = folio == null ? "orden" : folio.replaceAll("[^A-Za-z0-9-]", "-");
        return "cierre-" + limpio + ".pdf";
    }

    /** Imagen JPEG incrustada en el PDF con sus dimensiones y espacio de color. */
    private record Imagen(byte[] bytes, int ancho, int alto, int componentes) {}

    /** Ubicación de una imagen dentro de una página concreta. */
    private record Colocacion(int pagina, int indice, double x, double y, double ancho, double alto) {}

    /** Escritor PDF mínimo de una sola fuente tipográfica (Helvetica), tamaño carta vertical.
     * Dibuja texto, reglas e imágenes JPEG evitando dependencias de terceros. */
    private static final class Lienzo {
        private static final double ANCHO = 612d;
        private static final double ALTO = 792d;
        private static final double IZQ = 48d;
        private static final double DER = 564d;
        private static final double TOPE = 54d;
        private static final double PIE = 56d;
        private static final double FUENTE = 0.5d;

        private final List<String> paginas = new ArrayList<>();
        private final StringBuilder actual = new StringBuilder();
        private final List<Imagen> imagenes = new ArrayList<>();
        private final List<Colocacion> colocaciones = new ArrayList<>();
        private double y = ALTO - TOPE;

        private void nuevaPagina() {
            paginas.add(actual.toString());
            actual.setLength(0);
            y = ALTO - TOPE;
        }

        private void salto(double alto) {
            if (y - alto < PIE) nuevaPagina();
        }

        void espacio(double d) {
            y -= d;
            if (y < PIE) nuevaPagina();
        }

        void titulo(String txt) {
            salto(24);
            centrado(txt, true, 16);
            y -= 4;
        }

        void centrado(String txt, boolean negrita, double tamano) {
            salto(tamano + 6);
            String limpio = limpiar(txt);
            double ancho = anchoTexto(limpio, tamano);
            dibujar(limpio, (ANCHO - ancho) / 2, y, negrita, tamano);
            y -= tamano + 4;
        }

        void linea(String txt, boolean negrita, double tamano) {
            parrafo(txt, negrita, tamano, IZQ, DER - IZQ);
        }

        private void parrafo(String txt, boolean negrita, double tamano, double x, double ancho) {
            String limpio = limpiar(txt);
            if (limpio.isBlank()) {
                y -= tamano + 4;
                return;
            }
            int max = Math.max(12, (int) (ancho / (tamano * FUENTE)));
            for (String l : envolver(limpio, max)) {
                salto(tamano + 4);
                dibujar(l, x, y, negrita, tamano);
                y -= tamano + 4;
            }
        }

        void seccion(String txt) {
            espacio(8);
            linea(txt, true, 11);
            y -= 1;
        }

        private void regla() {
            salto(6);
            actual.append(num(IZQ)).append(' ').append(num(y)).append(" m ")
                    .append(num(DER)).append(' ').append(num(y)).append(" l S\n");
            y -= 5;
        }

        void tablaRefacciones(List<OrdenRefaccion> refacciones) {
            double cCant = IZQ;
            double cDesc = IZQ + 36;
            double cPrec = 430;
            double cImp = DER;
            salto(14);
            dibujar("Cant.", cCant, y, true, 9);
            dibujar("Descripción", cDesc, y, true, 9);
            derecha("P. unitario", cPrec, y, true, 9);
            derecha("Importe", cImp, y, true, 9);
            y -= 12;
            regla();
            if (refacciones == null || refacciones.isEmpty()) {
                parrafo("Sin refacciones registradas.", false, 9, cDesc, DER - cDesc);
                return;
            }
            for (OrdenRefaccion r : refacciones) {
                salto(13);
                dibujar(String.valueOf(r.getCantidad()), cCant, y, false, 9);
                dibujar(recortar(limpiar(r.getDescripcion()), 58), cDesc, y, false, 9);
                derecha(moneda(r.getPrecioUnitario()), cPrec, y, false, 9);
                derecha(moneda(r.getImporte()), cImp, y, false, 9);
                y -= 13;
            }
        }

        void totales(OrdenReparacion orden) {
            espacio(6);
            filaTotal("Mano de obra", moneda(orden.getManoObra()), false);
            filaTotal("Subtotal", moneda(orden.getSubtotal()), false);
            filaTotal("IVA (16%)", moneda(orden.getIva()), false);
            filaTotal("Total", moneda(orden.getTotal()), true);
        }

        private void filaTotal(String etiqueta, String monto, boolean negrita) {
            salto(14);
            derecha(etiqueta, 470, y, negrita, 10);
            derecha(monto, DER, y, negrita, 10);
            y -= 14;
        }

        /** Dibuja el bloque inferior con las dos firmas estampadas (imagen), su nombre y su sello de tiempo.
         * Incluye nombres impresos con espacios en blanco para firma física posterior al imprimir.
         * @param cliente nombre impreso del cliente
         * @param imgCliente imagen JPEG de la firma del cliente; puede ser null
         * @param fechaCliente fecha y hora de la firma del cliente
         * @param taller nombre impreso del representante del taller
         * @param imgTaller imagen JPEG de la firma del taller; puede ser null
         * @param fechaTaller fecha y hora de la firma del taller
         * @param administrador nombre del administrador del sistema para firma física
         */
        void firmas(String cliente, byte[] imgCliente, String fechaCliente,
                    String taller, byte[] imgTaller, String fechaTaller,
                    String administrador) {
            espacio(14);
            double mitad = (DER - IZQ) / 2;
            double anchoImg = 170d;
            double altoImg = 52d;
            salto(altoImg + 74);
            double top = y;

            // Nombres impresos con espacios para firma física (abajo del costo y presentación)
            double yNombres = top - altoImg - 30;
            dibujar("Administrador del sistema", IZQ + 24, yNombres, true, 9);
            dibujar("Cliente", IZQ + mitad + 24, yNombres, true, 9);
            double yLineaFisica = yNombres + 14;
            actual.append(num(IZQ + 24)).append(' ').append(num(yLineaFisica)).append(" m ")
                    .append(num(IZQ + 24 + 170)).append(' ').append(num(yLineaFisica)).append(" l S\n");
            actual.append(num(IZQ + mitad + 24)).append(' ').append(num(yLineaFisica)).append(" m ")
                    .append(num(IZQ + mitad + 24 + 170)).append(' ').append(num(yLineaFisica)).append(" l S\n");
            dibujar(recortar(administrador, 38), IZQ + 24, yLineaFisica + 8, false, 9);
            dibujar(recortar(cliente, 38), IZQ + mitad + 24, yLineaFisica + 8, false, 9);

            // Firmas digitales estampadas (si existen)
            double imgTop = top - 12;
            int idxCliente = imgCliente != null ? registrarImagen(imgCliente) : -1;
            int idxTaller = imgTaller != null ? registrarImagen(imgTaller) : -1;
            if (idxCliente >= 0) colocarImagen(idxCliente, IZQ + 24, imgTop - altoImg, anchoImg, altoImg);
            if (idxTaller >= 0) colocarImagen(idxTaller, IZQ + mitad + 24, imgTop - altoImg, anchoImg, altoImg);
            y = imgTop - altoImg - 60;
            double yLinea = y;
            actual.append(num(IZQ + 24)).append(' ').append(num(yLinea)).append(" m ")
                    .append(num(IZQ + 24 + anchoImg)).append(' ').append(num(yLinea)).append(" l S\n");
            actual.append(num(IZQ + mitad + 24)).append(' ').append(num(yLinea)).append(" m ")
                    .append(num(IZQ + mitad + 24 + anchoImg)).append(' ').append(num(yLinea)).append(" l S\n");
            y -= 12;
            dibujar(recortar(cliente, 38), IZQ + 24, y, false, 9);
            dibujar(recortar(taller, 38), IZQ + mitad + 24, y, false, 9);
            y -= 11;
            dibujar("Firmado el " + fechaCliente, IZQ + 24, y, false, 8);
            dibujar("Firmado el " + fechaTaller, IZQ + mitad + 24, y, false, 8);
            y -= 14;
            dibujar("De conformidad con el trabajo realizado y los importes totales expresados en este documento.", IZQ, y, false, 8);
            y -= 12;
        }

        /** Fotografía incrustable con sus dimensiones y leyenda. */
        record Foto(byte[] bytes, int ancho, int alto, String pie) {}

        /** Dibuja la cuadrícula de evidencia fotográfica en dos columnas con su recuadro y leyenda.
         * @param fotos miniaturas JPEG ya convertidas, en orden de captura
         */
        void fotos(List<Foto> fotos) {
            double anchoCaja = 250d;
            double altoCaja = 148d;
            double hueco = 16d;
            for (int i = 0; i < fotos.size(); i += 2) {
                salto(altoCaja + 30);
                double top = y;
                for (int j = i; j < Math.min(i + 2, fotos.size()); j++) {
                    Foto f = fotos.get(j);
                    double x = j % 2 == 0 ? IZQ : IZQ + anchoCaja + hueco;
                    actual.append(num(x)).append(' ').append(num(top - altoCaja)).append(' ')
                            .append(num(anchoCaja)).append(' ').append(num(altoCaja)).append(" re S\n");
                    double escala = Math.min(anchoCaja / f.ancho(), altoCaja / f.alto());
                    double ancho = f.ancho() * escala;
                    double alto = f.alto() * escala;
                    int idx = registrarImagen(f.bytes());
                    if (idx >= 0) {
                        colocarImagen(idx, x + (anchoCaja - ancho) / 2, top - (altoCaja - alto) / 2 - alto, ancho, alto);
                    }
                    dibujar(recortar(f.pie(), 46), x + 2, top - altoCaja - 12, false, 8);
                }
                y = top - altoCaja - 26;
            }
        }

        private void derecha(String txt, double xDerecha, double y, boolean negrita, double tamano) {
            String limpio = limpiar(txt);
            dibujar(limpio, xDerecha - anchoTexto(limpio, tamano), y, negrita, tamano);
        }

        private void dibujar(String contenido, double x, double y, boolean negrita, double tamano) {
            actual.append("BT /").append(negrita ? "F2" : "F1").append(' ')
                    .append(num(tamano)).append(" Tf 1 0 0 1 ")
                    .append(num(x)).append(' ').append(num(y)).append(" Tm (")
                    .append(escapar(contenido)).append(") Tj ET\n");
        }

        /** Registra una imagen JPEG; devuelve su índice o -1 si no es un JPEG válido. */
        private int registrarImagen(byte[] jpg) {
            int[] d = dimensionesJpeg(jpg);
            if (d == null || d[0] <= 0 || d[1] <= 0) return -1;
            int componentes = d[2] == 1 ? 1 : 3;
            imagenes.add(new Imagen(jpg, d[0], d[1], componentes));
            return imagenes.size() - 1;
        }

        /** Coloca una imagen ya registrada en la página actual dentro del recuadro indicado. */
        private void colocarImagen(int indice, double x, double y, double ancho, double alto) {
            colocaciones.add(new Colocacion(paginas.size(), indice, x, y, ancho, alto));
            actual.append("q ").append(num(ancho)).append(" 0 0 ").append(num(alto)).append(' ')
                    .append(num(x)).append(' ').append(num(y)).append(" cm /Im").append(indice + 1).append(" Do Q\n");
        }

        /** Ensambla el PDF (catálogo, páginas, fuentes, imágenes y tabla de referencias). */
        byte[] pdf() {
            if (actual.length() > 0) paginas.add(actual.toString());
            if (paginas.isEmpty()) paginas.add("");
            int n = paginas.size();
            int baseImagenes = 5 + 2 * n;

            Map<Integer, List<Integer>> xobjetos = new HashMap<>();
            for (Colocacion c : colocaciones) {
                List<Integer> lista = xobjetos.computeIfAbsent(c.pagina(), k -> new ArrayList<>());
                if (!lista.contains(c.indice())) lista.add(c.indice());
            }

            List<byte[]> objetos = new ArrayList<>();
            StringBuilder kids = new StringBuilder();
            for (int i = 0; i < n; i++) kids.append(6 + i * 2).append(" 0 R ");
            objetos.add(bytes("<< /Type /Catalog /Pages 2 0 R >>"));
            objetos.add(bytes("<< /Type /Pages /Kids [" + kids.toString().trim() + "] /Count " + n + " >>"));
            objetos.add(bytes("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"));
            objetos.add(bytes("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>"));
            for (int i = 0; i < n; i++) {
                int contId = 5 + i * 2;
                String contenido = paginas.get(i);
                objetos.add(bytes("<< /Length " + bytes(contenido).length + " >>\nstream\n" + contenido + "endstream"));
                StringBuilder recursos = new StringBuilder("/Font << /F1 3 0 R /F2 4 0 R >>");
                List<Integer> ids = xobjetos.get(i);
                if (ids != null && !ids.isEmpty()) {
                    recursos.append(" /XObject <<");
                    for (int idx : ids) recursos.append(" /Im").append(idx + 1).append(' ').append(baseImagenes + idx).append(" 0 R");
                    recursos.append(" >>");
                }
                objetos.add(bytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                        + "/Resources << " + recursos + " >> /Contents " + contId + " 0 R >>"));
            }
            for (Imagen im : imagenes) {
                objetos.add(objetoImagen(im));
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(bytes("%PDF-1.4\n"));
            int[] offsets = new int[objetos.size() + 1];
            for (int i = 0; i < objetos.size(); i++) {
                offsets[i + 1] = out.size();
                out.writeBytes(bytes((i + 1) + " 0 obj\n"));
                out.writeBytes(objetos.get(i));
                out.writeBytes(bytes("\nendobj\n"));
            }
            int inicioXref = out.size();
            StringBuilder xref = new StringBuilder("xref\n0 ").append(objetos.size() + 1)
                    .append("\n0000000000 65535 f \n");
            for (int i = 1; i <= objetos.size(); i++) {
                xref.append(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
            }
            out.writeBytes(bytes(xref.toString()));
            out.writeBytes(bytes("trailer\n<< /Size " + (objetos.size() + 1) + " /Root 1 0 R >>\nstartxref\n"
                    + inicioXref + "\n%%EOF\n"));
            return out.toByteArray();
        }

        /** Construye el objeto de imagen JPEG (XObject con filtro DCTDecode). */
        private static byte[] objetoImagen(Imagen im) {
            String color = im.componentes() == 1 ? "/DeviceGray" : "/DeviceRGB";
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.writeBytes(bytes("<< /Type /XObject /Subtype /Image /Width " + im.ancho() + " /Height " + im.alto()
                    + " /ColorSpace " + color + " /BitsPerComponent 8 /Filter /DCTDecode /Length "
                    + im.bytes().length + " >>\nstream\n"));
            o.writeBytes(im.bytes());
            o.writeBytes(bytes("\nendstream"));
            return o.toByteArray();
        }

        /** Lee dimensiones y número de componentes de un JPEG a partir de su marcador SOF. */
        private static int[] dimensionesJpeg(byte[] b) {
            if (b == null || b.length < 4) return null;
            if ((b[0] & 0xff) != 0xFF || (b[1] & 0xff) != 0xD8) return null;
            int i = 2;
            while (i + 9 < b.length) {
                if ((b[i] & 0xff) != 0xFF) { i++; continue; }
                int marker = b[i + 1] & 0xff;
                if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) { i += 2; continue; }
                if (marker == 0xD9 || marker == 0xDA) break;
                int len = ((b[i + 2] & 0xff) << 8) | (b[i + 3] & 0xff);
                if (len < 2) break;
                boolean sof = marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
                if (sof && i + 9 < b.length) {
                    int alto = ((b[i + 5] & 0xff) << 8) | (b[i + 6] & 0xff);
                    int ancho = ((b[i + 7] & 0xff) << 8) | (b[i + 8] & 0xff);
                    int componentes = b[i + 9] & 0xff;
                    return new int[]{ancho, alto, componentes};
                }
                i += 2 + len;
            }
            return null;
        }

        private static byte[] bytes(String s) {
            return s.getBytes(StandardCharsets.ISO_8859_1);
        }

        private static String num(double v) {
            return String.format(Locale.ROOT, "%.2f", v);
        }

        private static double anchoTexto(String s, double tamano) {
            return s.length() * tamano * FUENTE;
        }

        private static String recortar(String s, int max) {
            return s.length() <= max ? s : s.substring(0, max - 1) + "...";
        }

        private static List<String> envolver(String s, int max) {
            List<String> lineas = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            for (String palabra : s.split("\\s+")) {
                if (sb.length() > 0 && sb.length() + 1 + palabra.length() > max) {
                    lineas.add(sb.toString());
                    sb.setLength(0);
                }
                if (sb.length() > 0) sb.append(' ');
                sb.append(palabra);
            }
            if (sb.length() > 0) lineas.add(sb.toString());
            if (lineas.isEmpty()) lineas.add("");
            return lineas;
        }

        private static String limpiar(String s) {
            if (s == null) return "";
            return s.replace('\u2014', '-')
                    .replace('\u2013', '-')
                    .replace('\u2019', '\'')
                    .replace('\u00a0', ' ')
                    .replace('\r', ' ')
                    .replace('\n', ' ');
        }

        private static String escapar(String s) {
            StringBuilder sb = new StringBuilder(s.length());
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '(' || c == ')' || c == '\\') sb.append('\\').append(c);
                else if (c < 32 || c > 255) sb.append(' ');
                else sb.append(c);
            }
            return sb.toString();
        }
    }
}
