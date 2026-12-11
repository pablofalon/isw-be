package org.proyecto.business;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Component
public class PdfExportadorReporte implements ExportadorReporte {

    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
    private static final Font NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 10);

    @Override
    public FormatoExportacion formato() {
        return FormatoExportacion.PDF;
    }

    @Override
    public byte[] exportar(Reporte reporte, boolean incluirTotales) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.A4);
        try {
            PdfWriter escritor = PdfWriter.getInstance(documento, salida);
            documento.open();
            documento.add(new Paragraph("Reporte de tickets", TITULO));
            documento.add(new Paragraph("Período: " + FormatoFecha.dia(reporte.desde()) + " a " + FormatoFecha.dia(reporte.hasta()), NORMAL));
            documento.add(new Paragraph("Agrupado por: " + reporte.criterio(), NORMAL));
            documento.add(new Paragraph(" "));

            if (!reporte.sinDatos()) {
                agregarGraficos(documento, escritor, reporte);
            }

            PdfPTable tabla = new PdfPTable(new float[]{3, 1, 1, 1, 2});
            tabla.setWidthPercentage(100);
            for (String encabezado : new String[]{reporte.criterio().name(), "Tickets", "Abiertos", "Cerrados",
                    "Promedio de resolución (h)"}) {
                tabla.addCell(celda(encabezado, NEGRITA, Element.ALIGN_LEFT));
            }
            for (Reporte.Grupo grupo : reporte.grupos()) {
                agregarFila(tabla, grupo.clave(), grupo.cantidad(), grupo.abiertos(), grupo.cerrados(),
                        grupo.promedioResolucionHoras(), NORMAL);
            }
            if (incluirTotales) {
                Reporte.Totales totales = reporte.totales();
                agregarFila(tabla, "Total", totales.cantidad(), totales.abiertos(), totales.cerrados(),
                        totales.promedioResolucionHoras(), NEGRITA);
            }
            documento.add(tabla);
            documento.close();
            return salida.toByteArray();
        } catch (DocumentException e) {
            throw new ExportacionReporteException("No se pudo generar el archivo PDF", e);
        }
    }

    private static final Color[] PALETA = {
            new Color(0x25, 0x63, 0xEB), new Color(0x16, 0xA3, 0x4A), new Color(0xF5, 0x9E, 0x0B),
            new Color(0xDC, 0x26, 0x26), new Color(0x7C, 0x3A, 0xED), new Color(0x08, 0x91, 0xB2),
            new Color(0xDB, 0x27, 0x77), new Color(0x64, 0x74, 0x8B)};
    private static final Color COLOR_ABIERTOS = PALETA[2];
    private static final Color COLOR_CERRADOS = PALETA[1];
    private static final float ALTO_TORTA = 150;
    private static final float ALTO_FILA_BARRAS = 26;

    /** Grupos para graficar: los de menor cantidad se agregan en "Otros" para no saturar el gráfico. */
    private List<Reporte.Grupo> gruposParaGrafico(Reporte reporte) {
        List<Reporte.Grupo> grupos = reporte.grupos().stream().filter(g -> g.cantidad() > 0).toList();
        if (grupos.size() <= PALETA.length) {
            return grupos;
        }
        List<Reporte.Grupo> ordenados = new ArrayList<>(grupos);
        ordenados.sort(Comparator.comparingLong(Reporte.Grupo::cantidad).reversed());
        List<Reporte.Grupo> resultado = new ArrayList<>(ordenados.subList(0, PALETA.length - 1));
        List<Reporte.Grupo> resto = ordenados.subList(PALETA.length - 1, ordenados.size());
        resultado.add(new Reporte.Grupo("Otros", resto.stream().mapToLong(Reporte.Grupo::cantidad).sum(),
                resto.stream().mapToLong(Reporte.Grupo::abiertos).sum(),
                resto.stream().mapToLong(Reporte.Grupo::cerrados).sum(), null));
        return resultado;
    }

    /** Gráfico de torta (distribución) y de barras (abiertos vs. cerrados), dibujados como vectores. */
    private void agregarGraficos(Document documento, PdfWriter escritor, Reporte reporte) throws DocumentException {
        List<Reporte.Grupo> grupos = gruposParaGrafico(reporte);
        long total = grupos.stream().mapToLong(Reporte.Grupo::cantidad).sum();
        String criterio = reporte.criterio().name().toLowerCase(Locale.ROOT);
        BaseFont base = FontFactory.getFont(FontFactory.HELVETICA).getBaseFont();
        BaseFont baseNegrita = FontFactory.getFont(FontFactory.HELVETICA_BOLD).getBaseFont();
        PdfContentByte lienzo = escritor.getDirectContent();

        float izquierda = documento.left();
        float ancho = documento.right() - izquierda;

        // --- Torta ---
        float alto = Math.max(ALTO_TORTA, grupos.size() * 16f) + 24;
        necesitaEspacio(documento, escritor, alto + 10);
        float tope = escritor.getVerticalPosition(false);
        texto(lienzo, baseNegrita, 11, izquierda, tope - 10, "Distribución de tickets por " + criterio);
        float radio = ALTO_TORTA / 2 - 5;
        float cx = izquierda + radio + 5;
        float cy = tope - 24 - radio;
        double inicio = 90;
        for (int i = 0; i < grupos.size(); i++) {
            double barrido = 360.0 * grupos.get(i).cantidad() / total;
            lienzo.setColorFill(PALETA[i]);
            if (grupos.size() == 1) {
                lienzo.circle(cx, cy, radio);
            } else {
                lienzo.moveTo(cx, cy);
                lienzo.arc(cx - radio, cy - radio, cx + radio, cy + radio, (float) (inicio - barrido), (float) barrido);
                lienzo.lineTo(cx, cy);
            }
            lienzo.fill();
            inicio -= barrido;
        }
        lienzo.setColorStroke(Color.WHITE);
        lienzo.setLineWidth(1f);
        float leyendaX = cx + radio + 30;
        float y = tope - 30;
        for (int i = 0; i < grupos.size(); i++) {
            Reporte.Grupo grupo = grupos.get(i);
            lienzo.setColorFill(PALETA[i]);
            lienzo.rectangle(leyendaX, y - 1, 9, 9);
            lienzo.fill();
            long porcentaje = Math.round(100.0 * grupo.cantidad() / total);
            texto(lienzo, base, 9, leyendaX + 14, y, recortar(grupo.clave(), 28) + "  -  " + grupo.cantidad()
                    + " (" + porcentaje + "%)");
            y -= 16;
        }
        reservar(documento, escritor, alto);

        // --- Barras horizontales agrupadas ---
        float altoBarras = 40 + grupos.size() * ALTO_FILA_BARRAS;
        necesitaEspacio(documento, escritor, altoBarras + 10);
        tope = escritor.getVerticalPosition(false);
        texto(lienzo, baseNegrita, 11, izquierda, tope - 10, "Tickets abiertos y cerrados por " + criterio);
        lienzo.setColorFill(COLOR_ABIERTOS);
        lienzo.rectangle(izquierda, tope - 26, 9, 9);
        lienzo.fill();
        texto(lienzo, base, 9, izquierda + 14, tope - 25, "Abiertos");
        lienzo.setColorFill(COLOR_CERRADOS);
        lienzo.rectangle(izquierda + 80, tope - 26, 9, 9);
        lienzo.fill();
        texto(lienzo, base, 9, izquierda + 94, tope - 25, "Cerrados");

        long maximo = Math.max(1, grupos.stream().mapToLong(g -> Math.max(g.abiertos(), g.cerrados())).max().orElse(1));
        float etiquetaAncho = 120;
        float maxBarra = ancho - etiquetaAncho - 40;
        float fila = tope - 40;
        for (Reporte.Grupo grupo : grupos) {
            texto(lienzo, base, 9, izquierda, fila - 14, recortar(grupo.clave(), 22));
            barra(lienzo, base, izquierda + etiquetaAncho, fila - 10, maxBarra * grupo.abiertos() / maximo,
                    COLOR_ABIERTOS, grupo.abiertos());
            barra(lienzo, base, izquierda + etiquetaAncho, fila - 21, maxBarra * grupo.cerrados() / maximo,
                    COLOR_CERRADOS, grupo.cerrados());
            fila -= ALTO_FILA_BARRAS;
        }
        reservar(documento, escritor, altoBarras);
    }

    private void barra(PdfContentByte lienzo, BaseFont fuente, float x, float y, float largo, Color color, long valor) {
        lienzo.setColorFill(color);
        lienzo.rectangle(x, y, Math.max(largo, 1.5f), 9);
        lienzo.fill();
        texto(lienzo, fuente, 8, x + Math.max(largo, 1.5f) + 4, y + 1.5f, String.valueOf(valor));
    }

    private void texto(PdfContentByte lienzo, BaseFont fuente, float tamano, float x, float y, String contenido) {
        lienzo.beginText();
        lienzo.setColorFill(Color.BLACK);
        lienzo.setFontAndSize(fuente, tamano);
        lienzo.setTextMatrix(x, y);
        lienzo.showText(contenido);
        lienzo.endText();
    }

    private String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }

    /** Salta de página si lo que queda no alcanza para un bloque de la altura indicada. */
    private void necesitaEspacio(Document documento, PdfWriter escritor, float alto) {
        if (escritor.getVerticalPosition(false) - alto < documento.bottom()) {
            documento.newPage();
        }
    }

    /** Avanza el cursor del documento por debajo de un bloque dibujado directamente en el lienzo. */
    private void reservar(Document documento, PdfWriter escritor, float alto) throws DocumentException {
        Paragraph espacio = new Paragraph(" ");
        espacio.setLeading(alto);
        documento.add(espacio);
    }

    private void agregarFila(PdfPTable tabla, String clave, long cantidad, long abiertos, long cerrados,
                             Double promedio, Font fuente) {
        tabla.addCell(celda(clave, fuente, Element.ALIGN_LEFT));
        tabla.addCell(celda(String.valueOf(cantidad), fuente, Element.ALIGN_RIGHT));
        tabla.addCell(celda(String.valueOf(abiertos), fuente, Element.ALIGN_RIGHT));
        tabla.addCell(celda(String.valueOf(cerrados), fuente, Element.ALIGN_RIGHT));
        tabla.addCell(celda(promedio == null ? "-" : String.format(Locale.ROOT, "%.2f", promedio), fuente,
                Element.ALIGN_RIGHT));
    }

    private PdfPCell celda(String texto, Font fuente, int alineacion) {
        PdfPCell celda = new PdfPCell(new Phrase(texto, fuente));
        celda.setHorizontalAlignment(alineacion);
        celda.setPadding(4);
        return celda;
    }
}
