package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.Cursor;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.MotorDeSentimiento;
import bo.aportaya.publicidad.socios.dominio.MotorDeSentimiento.Polaridad;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Analitica;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.PuntoDeTendencia;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Resena;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Sugerencia;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.TerminoFrecuente;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.OpinionesDelSocioRepositorio;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * CU-150 · Ver la analitica y el sentimiento del socio, y atender sus reseñas y sugerencias. Agregados SOLO de reseñas
 * PUBLICADAS del rango (R-PUB-10: la reseña la habilita una compra entregada; R-PUB-11: la sugerencia tambien) con
 * {@link CalificacionAgregada} (CONGELADO); sentimiento por reglas ({@link MotorDeSentimiento}); tendencia por semana
 * (lunes, America/La_Paz); rango ≤ 366 dias (400 AP-CU150-01). Quien trabaja en algunas sucursales ve los numeros de esas. Responder: ADMIN y ATENCION; VENTAS → 403 AP-CU150-02;
 * una sola vez (409 AP-CU141-04) por el organismo de respuesta de CU-141 ({@link RespuestaDeResena}).
 */
@Service
public class CU150AnaliticaDelSocio {

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");
    private static final int RANGO_MAXIMO = 366;
    private static final Pattern CONTACTO = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+|(?:\\+?\\d[\\d\\s-]{6,}\\d)");

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final OpinionesDelSocioRepositorio opiniones;
    private final RespuestaDeResena respuesta;
    private final Reloj reloj;

    public CU150AnaliticaDelSocio(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            OpinionesDelSocioRepositorio opiniones,
            RespuestaDeResena respuesta,
            Reloj reloj) {
        this.tx = tx;
        this.roles = roles;
        this.opiniones = opiniones;
        this.respuesta = respuesta;
        this.reloj = reloj;
    }

    // ------------------------------------------------------------------ analitica

    public Analitica ver(UUID socioId, LocalDate desde, LocalDate hasta, ContextoSesion ctx) {
        LocalDate fin = hasta != null ? hasta : reloj.ahora().atZone(LA_PAZ).toLocalDate();
        LocalDate inicio = desde != null ? desde : fin.minusDays(89);
        if (inicio.isAfter(fin) || ChronoUnit.DAYS.between(inicio, fin) + 1 > RANGO_MAXIMO) {
            throw new ErrorDeSocio(400, "AP-CU150-01", "El rango va de 1 a 366 dias.", Map.of("campo", "desde"));
        }
        return tx.en(ctx, dsl -> {
            AccesoDelSocio acceso =
                    roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.ANALITICA_VER, "AP-CU150-02");
            var motor = new MotorDeSentimiento(opiniones.terminos(dsl));
            List<Resena> resenas =
                    Datos.comoSistema(dsl, () -> opiniones.publicadasDelRango(dsl, socioId, acceso, inicio, fin));
            long[] socio = new long[5];
            long[] productos = new long[5];
            int[] polaridades = new int[3];
            Map<String, int[]> terminos = new LinkedHashMap<>();
            TreeMap<LocalDate, long[]> semanas = new TreeMap<>();
            for (Resena r : resenas) {
                socio[r.estrellasSocio() - 1]++;
                productos[r.estrellasProducto() - 1]++;
                var s = motor.clasificar(r.texto(), r.estrellasSocio());
                polaridades[s.polaridad().ordinal()]++;
                s.menciones().forEach(m -> terminos.computeIfAbsent(m.termino() + "|" + m.polaridad(), k -> new int[1])[
                        0]++);
                LocalDate lunes = r.creadaEn()
                        .atZoneSameInstant(LA_PAZ)
                        .toLocalDate()
                        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                long[] sem = semanas.computeIfAbsent(lunes, k -> new long[7]);
                sem[r.estrellasSocio() - 1]++;
                sem[5] += s.polaridad() == Polaridad.POSITIVA ? 1 : 0;
                sem[6] += s.polaridad() == Polaridad.NEGATIVA ? 1 : 0;
            }
            List<PuntoDeTendencia> tendencia = new ArrayList<>();
            semanas.forEach(
                    (lunes, v) -> tendencia.add(new PuntoDeTendencia(lunes, agregado(v), (int) v[5], (int) v[6])));
            List<TerminoFrecuente> frecuentes = terminos.entrySet().stream()
                    .map(e -> new TerminoFrecuente(
                            e.getKey().split("\\|")[0], e.getKey().split("\\|")[1], e.getValue()[0]))
                    .sorted(Comparator.comparingInt(TerminoFrecuente::menciones)
                            .reversed()
                            .thenComparing(TerminoFrecuente::termino))
                    .limit(20)
                    .toList();
            var sug = Datos.comoSistema(dsl, () -> opiniones.sugerenciasDelRango(dsl, socioId, acceso, inicio, fin));
            return new Analitica(
                    inicio,
                    fin,
                    agregado(socio),
                    agregado(productos),
                    polaridades[Polaridad.POSITIVA.ordinal()],
                    polaridades[Polaridad.NEUTRA.ordinal()],
                    polaridades[Polaridad.NEGATIVA.ordinal()],
                    tendencia,
                    frecuentes,
                    sug.get("recibidas", Integer.class),
                    sug.get("sin_leer", Integer.class),
                    new CalificacionAgregada(
                            sug.get("e1", Long.class),
                            sug.get("e2", Long.class),
                            sug.get("e3", Long.class),
                            sug.get("e4", Long.class),
                            sug.get("e5", Long.class)),
                    // Un conteo de compras de otras personas, con el rol ya resuelto arriba: solo devuelve un numero.
                    Datos.comoSistema(dsl, () -> opiniones.ventasConfirmadas(dsl, socioId, acceso, inicio, fin)));
        });
    }

    // ------------------------------------------------------------------ reseñas

    public record PaginaDeResenas(List<Resena> items, CalificacionAgregada resumen, Optional<String> proximoCursor) {}

    public PaginaDeResenas resenas(
            UUID socioId, boolean sinResponder, Integer limite, String cursor, ContextoSesion ctx) {
        int n = Cursor.limite(limite, 20, 50);
        Optional<Cursor> desde = Cursor.leer(cursor);
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.RESENAS_VER, "AP-CU150-02");
            var filas = opiniones.resenas(
                    dsl,
                    socioId,
                    sinResponder,
                    desde.map(Cursor::marca).orElse(null),
                    desde.map(Cursor::id).orElse(null),
                    n + 1);
            Optional<String> proximo = filas.size() > n
                    ? Optional.of(new Cursor(
                                    filas.get(n - 1).creadaEn(),
                                    filas.get(n - 1).id())
                            .codificar())
                    : Optional.empty();
            return new PaginaDeResenas(
                    filas.subList(0, Math.min(n, filas.size())), opiniones.resumen(dsl, socioId), proximo);
        });
    }

    public Resena responder(UUID socioId, UUID resenaId, String texto, String clave, ContextoSesion ctx) {
        if (texto == null || texto.isBlank() || CONTACTO.matcher(texto).find()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(141, 3),
                    "La respuesta no puede llevar correos ni telefonos: escribila sin datos de contacto.");
        }
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.RESENAS_RESPONDER, "AP-CU150-02");
            switch (respuesta.responder(dsl, socioId, resenaId, texto.trim(), ctx.usuarioId(), clave)) {
                case NO_EXISTE -> throw ErrorDeSocio.noEncontrado();
                case YA_RESPONDIDA -> throw ErrorDeSocio.conflicto("AP-CU141-04", "Esa reseña ya tiene respuesta.");
                default -> {}
            }
            return opiniones.resena(dsl, socioId, resenaId).orElseThrow(ErrorDeSocio::noEncontrado);
        });
    }

    // ------------------------------------------------------------------ sugerencias

    public record PaginaDeSugerencias(List<Sugerencia> items, Optional<String> proximoCursor) {}

    public PaginaDeSugerencias sugerencias(
            UUID socioId, String estado, Integer limite, String cursor, ContextoSesion ctx) {
        if (estado != null && !Set.of("RECIBIDA", "LEIDA").contains(estado)) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Estado desconocido.", Map.of("campo", "estado"));
        }
        int n = Cursor.limite(limite, 20, 50);
        Optional<Cursor> desde = Cursor.leer(cursor);
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.SUGERENCIAS_VER, "AP-CU150-02");
            var filas = opiniones.sugerencias(
                    dsl,
                    socioId,
                    estado,
                    desde.map(Cursor::marca).orElse(null),
                    desde.map(Cursor::id).orElse(null),
                    n + 1);
            Optional<String> proximo = filas.size() > n
                    ? Optional.of(new Cursor(
                                    filas.get(n - 1).creadaEn(),
                                    filas.get(n - 1).id())
                            .codificar())
                    : Optional.empty();
            return new PaginaDeSugerencias(filas.subList(0, Math.min(n, filas.size())), proximo);
        });
    }

    public void marcarLeida(UUID socioId, UUID sugerenciaId, ContextoSesion ctx) {
        tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.SUGERENCIAS_GESTIONAR, "AP-CU150-02");
            if (opiniones.marcarLeida(dsl, socioId, sugerenciaId) != 1
                    && !opiniones.existeSugerencia(dsl, socioId, sugerenciaId)) {
                throw ErrorDeSocio.noEncontrado();
            }
            return null;
        });
    }

    private static CalificacionAgregada agregado(long[] v) {
        return new CalificacionAgregada(v[0], v[1], v[2], v[3], v[4]);
    }
}
