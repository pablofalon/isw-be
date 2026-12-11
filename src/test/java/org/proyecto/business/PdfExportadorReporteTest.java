package org.proyecto.business;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfExportadorReporteTest {

    private final PdfExportadorReporte exportador = new PdfExportadorReporte();

    private Reporte reporte(int cantidadGrupos) {
        List<Reporte.Grupo> grupos = new ArrayList<>();
        long total = 0;
        for (int i = 1; i <= cantidadGrupos; i++) {
            grupos.add(new Reporte.Grupo("Grupo " + i, i * 3, i, i * 2, 1.5 * i));
            total += i * 3;
        }
        return new Reporte(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 11), CriterioAgrupamiento.CATEGORIA,
                grupos, new Reporte.Totales(total, 0, 0, null));
    }

    @Test
    void generaPdfConGraficosParaUnoVariosYMuchosGrupos() throws Exception {
        for (int cantidad : new int[]{1, 3, 12}) {
            byte[] pdf = exportador.exportar(reporte(cantidad), true);
            assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.ISO_8859_1));
            String volcado = System.getProperty("reporte.pdf.dir");
            if (volcado != null) {
                Files.write(Path.of(volcado, "reporte-" + cantidad + ".pdf"), pdf);
            }
        }
    }

    @Test
    void sinDatosNoDibujaGraficos() {
        Reporte vacio = new Reporte(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 11),
                CriterioAgrupamiento.ESTADO, List.of(), new Reporte.Totales(0, 0, 0, null));
        assertTrue(exportador.exportar(vacio, true).length > 0);
    }
}
