package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PoliticaDeClave;
import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio.Emitido;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §4-§5 · la persona presenta el codigo de su correo y elige la clave nueva (ADR-099).
 *
 * <p>En UNA transaccion: la clave, el corte de todas las sesiones, el codigo consumido, el freno por intentos levantado y
 * los avisos. No abre sesion: la persona ingresa con la clave nueva.
 *
 * <p>No lanza para rechazar: el intento errado tiene que quedar escrito y una excepcion lo revertiria. Devuelve el rechazo
 * y la pagina lo traduce despues del {@code COMMIT}, como CU-04.
 */
@Service
public class CU09ConfirmarClaveOlvidada {

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final UsuarioRepositorio usuarios;
    private final AccesoRepositorio accesos;
    private final CredencialRepositorio credenciales;
    private final HasheadorDeCredencial hasheador;
    private final PersonaQueRecupera persona;
    private final PersonaQueRecuperaRepositorio frenos;
    private final ClaveOlvidadaRepositorio codigos;
    private final RastroDeClaveOlvidada rastro;
    private final CodigoDeRecuperacionAsistida asistida;
    private final Ids ids;
    private final Reloj reloj;
    private final TurnosDeCalculo turnos;
    private final ReglasDeClaveNueva reglas;
    private final Duration espera;
    private final int erroresPorDia;
    private final PisoDeRespuesta piso;

    public CU09ConfirmarClaveOlvidada(
            Datos datos,
            TransactionTemplate transaccion,
            UsuarioRepositorio usuarios,
            AccesoRepositorio accesos,
            CredencialRepositorio credenciales,
            HasheadorDeCredencial hasheador,
            PersonaQueRecuperaRepositorio personas,
            ClaveOlvidadaRepositorio codigos,
            RastroDeClaveOlvidada rastro,
            CodigoDeRecuperacionAsistida asistida,
            Ids ids,
            Reloj reloj,
            TurnosDeCalculo turnos,
            @Value("${identidad.clave.largo-minimo:8}") int largoMinimoDeClave,
            @Value("${identidad.clave.no-se-repiten:5}") int clavesQueNoSeRepiten,
            // El mismo plazo que frena sacar plata tras reinscribir el factor (ADR-038 §5).
            @Value("${aportaya.acceso.recuperacion.enfriamiento-factor:PT24H}") Duration espera,
            @Value("${aportaya.acceso.recuperacion.errores-por-dia:6}") int erroresPorDia,
            @Value("${aportaya.identidad.sin-enumeracion.piso-ms:0}") long pisoMs) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.usuarios = usuarios;
        this.accesos = accesos;
        this.credenciales = credenciales;
        this.hasheador = hasheador;
        this.persona = new PersonaQueRecupera(usuarios, personas);
        this.frenos = personas;
        this.codigos = codigos;
        this.rastro = rastro;
        this.asistida = asistida;
        this.ids = ids;
        this.reloj = reloj;
        this.turnos = turnos;
        this.reglas = new ReglasDeClaveNueva(
                new PoliticaDeClave(largoMinimoDeClave, clavesQueNoSeRepiten), credenciales, hasheador);
        this.espera = espera;
        this.erroresPorDia = erroresPorDia;
        this.piso = new PisoDeRespuesta(pisoMs);
    }

    public record Entrada(UUID pedidoId, String codigo, String claveNueva) {
        @Override
        public String toString() {
            return "Entrada[pedidoId=" + pedidoId + "]";
        }
    }

    public record Resultado(int sesionesCerradas, OffsetDateTime retirosDesde, ErrorDeNegocio rechazo) {
        public boolean exito() {
            return rechazo == null;
        }
    }

    public Resultado confirmar(Entrada entrada, InvitacionesDeCuenta.Origen origen) {
        long inicio = piso.iniciar();
        try {
            ContextoSesion ctx = ContextoSesion.deSistema(CU09PedirClaveOlvidada.PROCESO, origen.traza());
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var alTerminar = new java.util.concurrent.atomic.AtomicReference<CodigoDeRecuperacionAsistida.Cierre>();
            // El turno se pide antes de la transaccion y no incluye la espera del piso.
            Resultado resultado = turnos.con(
                    TurnosDeCalculo.Quien.PERSONA,
                    1,
                    () -> enTransaccion(ctx, dsl -> confirmarEn(dsl, entrada, origen, ahora, alTerminar)));
            // Recien con el cambio confirmado en la base (regla 96.3.4).
            if (alTerminar.get() != null) {
                asistida.avisarAlAnterior(alTerminar.get());
            }
            return resultado;
        } finally {
            piso.completar(inicio);
        }
    }

    /** Todo acceso a la base de este caso de uso pasa por aca: la transaccion y, adentro, el contexto de la sesion. */
    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> acto) {
        return transaccion.execute(estado -> datos.conContexto(ctx, acto));
    }

    private Resultado confirmarEn(
            DSLContext dsl,
            Entrada entrada,
            InvitacionesDeCuenta.Origen origen,
            OffsetDateTime ahora,
            java.util.concurrent.atomic.AtomicReference<CodigoDeRecuperacionAsistida.Cierre> alTerminar) {
        Optional<UUID> duenia = codigos.personaDe(dsl, entrada.pedidoId());
        if (duenia.isEmpty()) {
            return rechazo(codigoInvalido());
        }
        UUID usuario = duenia.get();
        // Primero la persona y despues la fila: dos codigos distintos de la misma persona no se traban entre si.
        accesos.serializarPorUsuario(dsl, usuario);
        Emitido emitido = codigos.paraConfirmar(dsl, entrada.pedidoId());
        if (!emitido.expiraEn().isAfter(ahora)) {
            return fallo(dsl, emitido, "EXPIRADO", origen, ahora);
        }
        if (!emitido.admiteIntentos() || codigos.erroresDelDia(dsl, usuario, ahora) >= erroresPorDia) {
            return fallo(dsl, emitido, "BLOQUEADO_POR_INTENTOS", origen, ahora);
        }
        if (!codigos.coincide(emitido, entrada.codigo())) {
            codigos.contarFallo(dsl, emitido.id(), ahora);
            return fallo(dsl, emitido, "CODIGO_INCORRECTO", origen, ahora);
        }
        if (emitido.consumido()) {
            return repetida(dsl, emitido, entrada, origen, ahora);
        }
        if (!persona.puede(dsl, usuario, ahora)) {
            return rechazo(codigoInvalido());
        }
        ErrorDeNegocio debil = reglas.evaluar(dsl, usuario, entrada.claveNueva());
        if (debil != null) {
            // Quien llego aca ya probo el codigo: se le dice que corregir y el codigo sigue sirviendo.
            return rechazo(debil);
        }

        // Si el codigo salio de una recuperacion asistida, el correo nuevo pasa a ser el de la cuenta en este mismo
        // acto.
        var cierre = asistida.completar(dsl, emitido.id(), usuario, ahora);
        if (!cierre.sirve()) {
            return rechazo(codigoInvalido());
        }
        credenciales.fijarClave(
                dsl, usuario, hasheador.hashear(entrada.claveNueva().toCharArray()), hasheador.parametros(), ahora);
        int cerradas = credenciales.cerrarSesiones(
                dsl, usuario, Optional.empty(), "la persona recupero su clave con un codigo", ahora);
        credenciales.quitarConfianza(dsl, usuario);
        codigos.consumir(dsl, emitido, ahora);
        frenos.levantarFrenoPorIntentos(dsl, usuario, ahora);
        anotar(dsl, emitido, "VALIDO", origen, ahora);
        rastro.registrar(dsl, usuario, cerradas, UUID.fromString(origen.traza().id()), ahora);
        alTerminar.set(cierre);
        return new Resultado(cerradas, ahora.plus(espera), null);
    }

    /** La respuesta se perdio y la app repite: el mismo codigo con la MISMA clave ya puesta responde igual, sin efecto. */
    private Resultado repetida(
            DSLContext dsl,
            Emitido emitido,
            Entrada entrada,
            InvitacionesDeCuenta.Origen origen,
            OffsetDateTime ahora) {
        boolean mismaClave = usuarios.hashDeCredencial(dsl, emitido.usuarioId())
                .map(hash -> hasheador.coincide(entrada.claveNueva().toCharArray(), hash))
                .orElse(false);
        if (!mismaClave) {
            codigos.contarFallo(dsl, emitido.id(), ahora);
            return fallo(dsl, emitido, "YA_CONSUMIDO", origen, ahora);
        }
        return new Resultado(0, emitido.consumidoEn().plus(espera), null);
    }

    private Resultado fallo(
            DSLContext dsl, Emitido emitido, String motivo, InvitacionesDeCuenta.Origen origen, OffsetDateTime ahora) {
        anotar(dsl, emitido, motivo, origen, ahora);
        return rechazo(codigoInvalido());
    }

    private void anotar(
            DSLContext dsl,
            Emitido emitido,
            String resultado,
            InvitacionesDeCuenta.Origen origen,
            OffsetDateTime ahora) {
        codigos.anotarIntento(dsl, ids.nuevo(), emitido.id(), resultado, origen.ip(), origen.agente(), ahora);
    }

    private static Resultado rechazo(ErrorDeNegocio error) {
        return new Resultado(0, null, error);
    }

    /** Un solo texto: no distingue errado, vencido, usado ni un pedido que nunca existio. */
    public static ErrorDeNegocio codigoInvalido() {
        return new ErrorDeNegocio(
                CodigoError.de(9, 4), "Ese codigo no es correcto o ya no sirve. Revisalo o pedi uno nuevo.");
    }
}
