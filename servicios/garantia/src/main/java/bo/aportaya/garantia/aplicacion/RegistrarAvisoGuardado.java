package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.InicioDelPlazo;
import bo.aportaya.garantia.dominio.PlazoDelExpediente;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ConstanciasDeAviso;
import bo.aportaya.garantia.infraestructura.ConstanciasDeAviso.Origen;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R-GAR-21 (regla 91.4) · el plazo para defenderse corre desde que consta aca que el aviso a la persona se guardo, no desde
 * que se abrio el expediente ({@link InicioDelPlazo}). {@code notificaciones} lo confirma y aca se anota, una sola vez por expediente y tipo.
 *
 * <p>Idempotente en dos capas: la marca del mensaje ({@code evento_consumido}) y el unico de la constancia. La marca y la
 * constancia van en la misma transaccion.
 */
@Service
public class RegistrarAvisoGuardado {

    static final String CONSUMIDOR = "garantia.constancia-de-aviso";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f8");

    public enum Resultado {
        REGISTRADO,
        YA_CONSTABA,
        /** Se aviso un descargo aceptado: no abre ningun plazo. */
        SIN_PLAZO,
        DUPLICADO
    }

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final ApelacionRepositorio apelaciones;
    private final Reloj reloj;
    private final CalendarioHabil calendario;
    private final DiasParaResponder diasParaResponder;
    private final FirmezaDelExpediente firmeza;
    private final RestriccionDelExpediente restricciones;
    private final ConstanciasDeAviso constancias = new ConstanciasDeAviso();
    private final Consumidos consumidos = new Consumidos("garantia");

    public RegistrarAvisoGuardado(
            Datos datos,
            ExpedienteRepositorio expedientes,
            ApelacionRepositorio apelaciones,
            Outbox outbox,
            Reloj reloj,
            CalendarioHabil calendario,
            @Value("${aportaya.incumplimiento.dias-habiles-de-descargo}") int diasDeDescargo,
            @Value("${aportaya.incumplimiento.dias-habiles-de-apelacion}") int diasDeApelacion) {
        this.datos = datos;
        this.expedientes = expedientes;
        this.apelaciones = apelaciones;
        this.reloj = reloj;
        this.calendario = calendario;
        this.firmeza = new FirmezaDelExpediente(expedientes, apelaciones);
        this.restricciones = new RestriccionDelExpediente(outbox);
        this.diasParaResponder = new DiasParaResponder(calendario, diasDeDescargo, diasDeApelacion);
    }

    @Transactional
    public Resultado registrar(AvisoGuardado aviso) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(aviso.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, aviso.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            var expediente = expedientes
                    .bloquear(dsl, aviso.expedienteId())
                    .orElseThrow(() -> new AvisoQueNoCorresponde("no existe el expediente " + aviso.expedienteId()));
            if (!expediente.usuarioId().equals(aviso.usuarioId())) {
                // Avisarle a otra persona no es avisarle a esta: su plazo no puede empezar a correr.
                throw new AvisoQueNoCorresponde(
                        "el aviso del expediente " + aviso.expedienteId() + " se guardo para otra persona");
            }
            // Despues del candado: lo que se espero en la fila no se le descuenta a la persona.
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            OffsetDateTime hecho = expediente.detectadoEn();
            if (aviso.tipo() == Tipo.DESCARGO_RESUELTO) {
                var rechazo = apelaciones
                        .descargoDe(dsl, expediente.id())
                        .filter(d -> "RECHAZADO".equals(d.estado()) && d.resueltoEn() != null);
                if (rechazo.isEmpty()) {
                    return Resultado.SIN_PLAZO;
                }
                hecho = rechazo.get().resueltoEn();
            }
            if (aviso.tipo() == Tipo.APELACION_RESUELTA) {
                if (!firmeza.rechazoPorAvisar(dsl, expediente.id())) {
                    return Resultado.SIN_PLAZO;
                }
                hecho = apelaciones
                        .apelacionDe(dsl, expediente.id())
                        .orElseThrow()
                        .resueltaEn();
            }
            OffsetDateTime desde = InicioDelPlazo.desde(aviso.guardadoEn(), hecho, ahora)
                    .orElseThrow(() -> new AvisoQueNoCorresponde(
                            "la fecha del aviso del expediente " + aviso.expedienteId() + " es imposible"));
            if (!constancias.registrar(
                    dsl,
                    expediente.id(),
                    aviso.tipo(),
                    Origen.AVISO,
                    aviso.guardadoEn(),
                    aviso.tipo() == Tipo.APELACION_RESUELTA
                            ? ConstanciasDeAviso.sinPlazo(desde)
                            : limite(aviso, desde, diasParaResponder.de(dsl, expediente.id(), aviso.tipo())),
                    aviso.eventoId(),
                    ahora)) {
                return Resultado.YA_CONSTABA;
            }
            if (firmeza.de(dsl, expediente, ahora).puedeResponder()) {
                restricciones.levantarPorPlazoAbierto(dsl, expediente, ctx, ahora);
            }
            return Resultado.REGISTRADO;
        });
    }

    /**
     * Si la cuenta y lo que leyo la persona no coinciden, vale lo mas tarde: el plazo no se le corre en contra. Una fecha
     * mostrada mas alla del doble del plazo no es una diferencia de calendario: se rechaza, o el caso no terminaria nunca.
     */
    private OffsetDateTime limite(AvisoGuardado aviso, OffsetDateTime desde, int dias) {
        OffsetDateTime contado = PlazoDelExpediente.limite(desde, dias, calendario);
        OffsetDateTime mostrada = aviso.fechaLimite().filter(contado::isBefore).orElse(contado);
        if (mostrada.isAfter(PlazoDelExpediente.limite(desde, 2 * dias, calendario))) {
            throw new AvisoQueNoCorresponde(
                    "la fecha limite mostrada del expediente " + aviso.expedienteId() + " es imposible");
        }
        return mostrada;
    }

    /** El aviso no es de ese expediente o de esa persona: no se anota nada. Lleva ids, nunca datos de la persona. */
    public static final class AvisoQueNoCorresponde extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        public AvisoQueNoCorresponde(String motivo) {
            super("Aviso guardado que no corresponde: " + motivo);
        }
    }
}
