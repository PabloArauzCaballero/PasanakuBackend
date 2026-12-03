package bo.aportaya.grupos;

import bo.aportaya.grupos.dominio.OrdenPorCalificacion;
import bo.aportaya.grupos.dominio.puertos.CalificacionesParaOrden;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * DOBLE declarado de {@code transparencia} para las pruebas del inicio (regla 65): cumple el contrato del puerto
 * {@link CalificacionesParaOrden} ({@code GET /reputacion/calificaciones/de-personas}) sin el servicio real. Por omision
 * todos responden SIN historial; cada prueba fija los puntajes que necesita, o lo «apaga» (sin respuesta) o le hace
 * omitir a alguien (respuesta incompleta). Registra cuantas veces se le pregunto. El cliente HTTP real se prueba aparte
 * contra un servidor HTTP de prueba ({@code CalificacionesPorHttpTest}). Datos sinteticos.
 */
final class DobleDeCalificaciones implements CalificacionesParaOrden {

    private final Map<UUID, OrdenPorCalificacion.Calificacion> puntajes = new HashMap<>();
    private final List<Collection<UUID>> preguntas = new ArrayList<>();
    private boolean caido;
    private UUID omitido;

    /** Fija un puntaje con historial (modelo v1, un factor sintetico que lo explica entero). */
    DobleDeCalificaciones conPuntaje(UUID usuario, String puntaje) {
        BigDecimal valor = new BigDecimal(puntaje);
        puntajes.put(
                usuario,
                new OrdenPorCalificacion.Calificacion(
                        usuario,
                        true,
                        valor,
                        "v1",
                        OffsetDateTime.parse("2026-11-30T12:00:00Z"),
                        List.of(new OrdenPorCalificacion.Factor("PUNTUALIDAD", valor))));
        return this;
    }

    /** Transparencia caida, 403 o respuesta ilegible: el puerto contesta vacio. */
    DobleDeCalificaciones caido() {
        this.caido = true;
        return this;
    }

    /** Una respuesta que no trae a esta persona (lo que hace el adaptador real con un hueco: vacio). */
    DobleDeCalificaciones sinResponderA(UUID usuario) {
        this.omitido = usuario;
        return this;
    }

    int vecesPreguntado() {
        return preguntas.size();
    }

    @Override
    public Optional<Map<UUID, OrdenPorCalificacion.Calificacion>> de(Collection<UUID> usuarios) {
        preguntas.add(List.copyOf(usuarios));
        if (caido) return Optional.empty();
        Map<UUID, OrdenPorCalificacion.Calificacion> salida = new LinkedHashMap<>();
        for (UUID u : usuarios) {
            if (u.equals(omitido)) continue;
            salida.put(u, puntajes.getOrDefault(u, OrdenPorCalificacion.Calificacion.sinHistorial(u)));
        }
        return Optional.of(salida);
    }
}
