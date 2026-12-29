package bo.aportaya.cumplimiento.aplicacion;

import java.util.List;

/** Los estados por los que se puede filtrar cada bandeja del tablero de cumplimiento. */
final class EstadosDelTablero {

    static final List<String> ESTADOS_REPORTE =
            List.of("PENDIENTE", "GENERADO", "REVISADO", "APROBADO", "ENVIADO", "OBSERVADO", "RECHAZADO");
    static final List<String> ESTADOS_REQUERIMIENTO =
            List.of("RECIBIDO", "EN_PROCESO", "RESPONDIDO", "VENCIDO", "ARCHIVADO");
    static final List<String> ESTADOS_EVENTO = List.of("REGISTRADO", "EN_ANALISIS", "EN_REMEDIACION", "CERRADO");
    static final List<String> ESTADOS_INCIDENTE =
            List.of("DETECTADO", "EN_CONTENCION", "CONTENIDO", "ERRADICADO", "CERRADO");

    private EstadosDelTablero() {}
}
