package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Si un telefono ya tiene cuenta.
 *
 * <p>La pregunta {@code grupos} antes de invitar: invitar a quien ya es participante es
 * ruido, y para saberlo hay que poder ir del telefono al usuario.
 *
 * <p>Devuelve el identificador y nada mas. Sin permiso, una ruta que contesta si un
 * telefono tiene cuenta es una forma de enumerar clientes.
 *
 * <p>F1.L4.M19 (IDCU-SEG-093): la ruta es de servicio a servicio ({@code SERVICIO_GRUPOS}) y tiene un TOPE PERSISTENTE por
 * actor: cada busqueda se cuenta en {@code tope_de_consulta} (encuentre o no) y deja una fila {@code BUSQUEDA} en el rastro de acceso,
 * y quien llega al tope de la hora recibe el error del limite sin que se consulte nada. El tope vive en la base, no en memoria:
 * lo comparten todas las replicas y sobrevive a un reinicio. Ya no se impersona al sistema con el identificador del actor: la unica lectura ajena es
 * el identificador de quien tiene ese telefono, con el rol de sistema solo lo que dura esa consulta.
 */
@Service
public class BuscarPorTelefono {

    private static final String JUSTIFICACION_DE_LA_BUSQUEDA = "CU-69: busqueda por telefono (SERVICIO_GRUPOS)";

    private final Datos datos;
    private final UsuarioRepositorio usuarios;
    private final Reloj reloj;
    private final int topePorVentana;

    public BuscarPorTelefono(Datos datos, UsuarioRepositorio usuarios) {
        this(datos, usuarios, Reloj.delSistema(), 600);
    }

    @Autowired
    public BuscarPorTelefono(
            Datos datos,
            UsuarioRepositorio usuarios,
            Reloj reloj,
            @Value("${aportaya.identidad.busqueda-por-telefono.tope-por-hora:600}") int topePorVentana) {
        if (topePorVentana < 1) {
            throw new IllegalStateException(
                    "aportaya.identidad.busqueda-por-telefono.tope-por-hora tiene que ser >= 1");
        }
        this.datos = datos;
        this.usuarios = usuarios;
        this.reloj = reloj;
        this.topePorVentana = topePorVentana;
    }

    /** D9 (H7.S5.M2 fila 2): si la busqueda encuentra a una persona deja rastro sobre ella, misma transaccion. */
    @Transactional
    public Optional<UUID> ejecutar(String telefonoE164, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            // El tope vive en la base y se cuenta con una sola sentencia atomica: dos busquedas simultaneas del mismo
            // actor
            // (o de dos replicas) nunca lo superan. Sin fila devuelta = tope alcanzado; no se consulta nada.
            // La tabla de topes es de control del sistema, no dato de la persona: se escribe con el rol de sistema solo
            // lo que dura la sentencia (la politica de fila no deja escribirla al actor).
            var contada = Datos.comoSistema(
                    dsl,
                    () -> dsl.fetchOne(
                            """
                    INSERT INTO identidad.tope_de_consulta (usuario_id, operacion, ventana_desde, cantidad)
                    VALUES (?, 'BUSQUEDA_TELEFONO', date_trunc('hour', ?::timestamptz), 1)
                    ON CONFLICT (usuario_id, operacion, ventana_desde)
                    DO UPDATE SET cantidad = identidad.tope_de_consulta.cantidad + 1
                    WHERE identidad.tope_de_consulta.cantidad < ?
                    RETURNING cantidad
                    """,
                            ctx.usuarioId(),
                            ahora,
                            topePorVentana));
            if (contada == null) {
                // El rechazo no consulta el telefono ni deja otro rastro: solo el hecho, sin el numero (regla 90.2.1).
                throw new ErrorDeNegocio(
                        CodigoError.de(69, 8), "Alcanzaste el limite de busquedas por hora. Proba mas tarde.");
            }
            // La fila de la busqueda cuenta el intento, encuentre o no (enumerar con numeros que no existen es el
            // abuso).
            // El afectado es el propio actor: no se fabrica rastro sobre una persona que no esta (D9).
            registrarBusqueda(dsl, ctx.usuarioId(), ipOrigen, ahora);
            Optional<UUID> encontrado = Datos.comoSistema(dsl, () -> usuarios.porTelefono(dsl, telefonoE164));
            // El rastro sobre la persona encontrada lo escribe el sistema (la politica de fila de la bitacora no deja
            // escribir sobre otra persona al actor); quien actuo sigue constando en el consultor del rastro.
            encontrado.ifPresent(persona -> Datos.comoSistema(dsl, () -> {
                RastroDeLectura.registrar(
                        dsl,
                        ctx.usuarioId(),
                        persona,
                        "TELEFONO",
                        "CU-69: busqueda de una persona por telefono (SERVICIO_GRUPOS)",
                        ipOrigen,
                        ahora);
                return null;
            }));
            return encontrado;
        });
    }

    private static void registrarBusqueda(org.jooq.DSLContext dsl, UUID actor, String ipOrigen, OffsetDateTime ahora) {
        if (ipOrigen == null || ipOrigen.isBlank()) {
            throw new IllegalArgumentException("El rastro de una busqueda exige el origen de la peticion.");
        }
        dsl.execute(
                """
                INSERT INTO comun.registro_acceso_datos (usuario_consultor_id, usuario_afectado_id, tipo_dato, operacion,
                                                         justificacion, cantidad_registros, ip_origen, fecha_hora)
                VALUES (?, ?, 'TELEFONO', 'BUSQUEDA', ?, 0, ?::inet, ?::timestamptz)
                """,
                actor,
                actor,
                JUSTIFICACION_DE_LA_BUSQUEDA,
                ipOrigen,
                ahora);
    }
}
