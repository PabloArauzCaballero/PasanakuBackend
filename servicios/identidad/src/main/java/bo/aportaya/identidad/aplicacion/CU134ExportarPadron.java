package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante.Busqueda;
import bo.aportaya.identidad.dominio.Enmascarado;
import bo.aportaya.identidad.dominio.RegistroDeParticipante.Fila;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-134 · la descarga del padron (E13 H2.S1.M3). La arma el servicio dueno del dato, enmascarada: codigo, nombre
 * abreviado, estado y marcas, sin contacto. Una fila de rastro por persona en la misma transaccion (R-SEG-02): si no se
 * puede escribir, no sale ningun archivo. Cuenta para el mismo tope por hora que la busqueda.
 */
@Service
public class CU134ExportarPadron {

    /** Tope de filas de un archivo, el mismo que la descarga del personal; no es una cifra regulatoria. */
    static final int FILAS_MAXIMAS_DEL_ARCHIVO = 5000;

    private static final int POR_PAGINA = 100;

    private final Datos datos;
    private final ParticipantesRepositorio participantes;
    private final CU134ConsultarParticipante consulta;
    private final Reloj reloj;
    private final int filasMaximas;

    public CU134ExportarPadron(
            Datos datos, ParticipantesRepositorio participantes, CU134ConsultarParticipante consulta, Reloj reloj) {
        this(datos, participantes, consulta, reloj, FILAS_MAXIMAS_DEL_ARCHIVO);
    }

    @Autowired
    public CU134ExportarPadron(
            Datos datos,
            ParticipantesRepositorio participantes,
            CU134ConsultarParticipante consulta,
            Reloj reloj,
            @Value("${aportaya.padron.filas-maximas:5000}") int filasMaximas) {
        this.filasMaximas = filasMaximas;
        this.datos = datos;
        this.participantes = participantes;
        this.consulta = consulta;
        this.reloj = reloj;
    }

    /** El pedido como busqueda sin contacto: es lo que se cuenta y lo que queda si el tope lo frena. */
    public static Busqueda pedido(Optional<String> estado, String justificacion, String ticketSoporteId) {
        return new Busqueda(
                Optional.empty(),
                Optional.empty(),
                estado,
                justificacion,
                ticketSoporteId,
                Optional.empty(),
                Optional.empty(),
                POR_PAGINA);
    }

    /**
     * Quien pidio la descarga, cuando, cuantas filas saldrian y con que filtro. Va en su propia transaccion y ANTES de
     * armar el archivo: queda aunque la descarga falle a mitad. No lleva a nadie de los descargados ni texto libre.
     */
    @Transactional
    public void anotarDescarga(Busqueda pedido, String ip, ContextoSesion ctx) {
        CU134ConsultarParticipante.exigirJustificacion(pedido.justificacion());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        String filtro = pedido.estado().map(e -> "estado=" + e).orElse("sin filtro");
        datos.conContexto(ctx, dsl -> {
            participantes.registrarLectura(
                    dsl,
                    ctx.usuarioId(),
                    ctx.usuarioId(),
                    "FICHA_PARTICIPANTE",
                    "EXPORTACION",
                    "Descarga del padron pedida. Filtro: " + filtro,
                    null,
                    participantes.contarParaDescarga(dsl, pedido.estado(), filasMaximas),
                    ip,
                    ahora);
            return null;
        });
    }

    @Transactional
    public String exportar(Busqueda pedido, String ip, ContextoSesion ctx) {
        CU134ConsultarParticipante.exigirJustificacion(pedido.justificacion());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            consulta.contarBusqueda(dsl, pedido, ctx, ahora);
            List<Fila> filas = new ArrayList<>();
            Optional<OffsetDateTime> antesDe = Optional.empty();
            Optional<UUID> antesDeId = Optional.empty();
            while (filas.size() < filasMaximas) {
                int pedidas = Math.min(POR_PAGINA, filasMaximas - filas.size());
                List<Fila> pagina = participantes.buscar(
                        dsl, Optional.empty(), Optional.empty(), pedido.estado(), antesDe, antesDeId, pedidas, ahora);
                filas.addAll(pagina);
                if (pagina.size() < pedidas) {
                    break;
                }
                Fila ultima = pagina.get(pagina.size() - 1);
                antesDe = Optional.of(ultima.fechaRegistro());
                antesDeId = Optional.of(ultima.usuarioId());
            }
            // Con el archivo lleno se mira si queda alguien mas: esa persona no sale, solo se avisa del corte.
            boolean recortado = filas.size() == filasMaximas
                    && !participantes
                            .buscar(
                                    dsl,
                                    Optional.empty(),
                                    Optional.empty(),
                                    pedido.estado(),
                                    antesDe,
                                    antesDeId,
                                    1,
                                    ahora)
                            .isEmpty();
            // Vacia tambien queda rastro, con cantidad 0 y el propio actor, como en la busqueda.
            if (filas.isEmpty()) {
                registrar(dsl, ctx.usuarioId(), ctx.usuarioId(), pedido, 0, ip, ahora);
            }
            filas.forEach(f -> registrar(dsl, ctx.usuarioId(), f.usuarioId(), pedido, 1, ip, ahora));
            return recortado ? aCsv(filas) + avisoDeRecorte(filas.size()) : aCsv(filas);
        });
    }

    private void registrar(
            org.jooq.DSLContext dsl,
            UUID quien,
            UUID afectado,
            Busqueda pedido,
            int cantidad,
            String ip,
            OffsetDateTime ahora) {
        participantes.registrarLectura(
                dsl,
                quien,
                afectado,
                "FICHA_PARTICIPANTE",
                "EXPORTACION",
                pedido.justificacion(),
                pedido.ticketSoporteId(),
                cantidad,
                ip,
                ahora);
    }

    static String aCsv(List<Fila> filas) {
        StringBuilder csv = new StringBuilder(
                "codigoPublico,nombreAbreviado,estado,nivelKyc,fechaRegistro,restriccion,bloqueo,medidaEnCurso\n");
        for (Fila f : filas) {
            csv.append(String.join(
                            ",",
                            ExportarUsuariosInternos.celda(f.codigoPublico()),
                            ExportarUsuariosInternos.celda(Enmascarado.nombreAbreviado(f.nombres(), f.apellidos())),
                            ExportarUsuariosInternos.celda(f.estado()),
                            ExportarUsuariosInternos.celda(f.nivelKyc()),
                            ExportarUsuariosInternos.celda(f.fechaRegistro().toString()),
                            si(f.tieneRestriccion()),
                            si(f.tieneBloqueo()),
                            si(f.tieneMedidaEnCurso())))
                    .append('\n');
        }
        return csv.toString();
    }

    /** Ultima linea de un archivo cortado; la pantalla la reconoce por el comienzo. */
    static String avisoDeRecorte(int filas) {
        return ExportarUsuariosInternos.celda("AVISO: archivo recortado a " + filas
                        + " filas. Hay mas participantes que no estan en este archivo; filtra por estado.")
                + "\n";
    }

    private static String si(boolean valor) {
        return valor ? "SI" : "NO";
    }
}
