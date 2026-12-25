package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.CambioDeAcceso;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.AccesosDePersonas;
import bo.aportaya.garantia.infraestructura.AccesosDePersonas.Freno;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R-GAR-22 (regla 91.4) · quien no puede entrar a su cuenta no puede defenderse. Al anotar el bloqueo, la constancia cuyo
 * plazo corria deja de valer; al recuperar el acceso se publica de nuevo el hecho y el plazo corre con ese aviso ({@link DiasParaResponder}).
 *
 * <p>El mensaje puede llegar tarde o desordenado: cada vez se mira el ultimo freno entero, no solo lo que trajo este. Si en
 * el medio se restringio a la persona por un plazo que ya no vale, se levanta.
 */
@Service
public class RegistrarCambioDeAcceso {

    static final String CONSUMIDOR = "garantia.cambio-de-acceso";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000fa");

    public enum Resultado {
        REGISTRADO,
        YA_CONSTABA,
        DUPLICADO
    }

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final FirmezaDelExpediente firmeza;
    private final AvisarDeNuevo avisos;
    private final RestriccionDelExpediente restricciones;
    private final Reloj reloj;
    private final AccesosDePersonas accesos = new AccesosDePersonas();
    private final Consumidos consumidos = new Consumidos("garantia");

    public RegistrarCambioDeAcceso(
            Datos datos,
            ExpedienteRepositorio expedientes,
            FirmezaDelExpediente firmeza,
            AvisarDeNuevo avisos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.expedientes = expedientes;
        this.firmeza = firmeza;
        this.avisos = avisos;
        this.restricciones = new RestriccionDelExpediente(outbox);
        this.reloj = reloj;
    }

    @Transactional
    public Resultado registrar(CambioDeAcceso cambio) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(cambio.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, cambio.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            accesos.bloquear(dsl, cambio.usuarioId());
            if (!accesos.registrar(dsl, cambio, ahora())) {
                return Resultado.YA_CONSTABA;
            }
            accesos.alcanzados(dsl, cambio.usuarioId()).forEach(id -> atender(dsl, id, ctx));
            return Resultado.REGISTRADO;
        });
    }

    private void atender(DSLContext dsl, UUID id, ContextoSesion ctx) {
        Expediente e = expedientes.bloquear(dsl, id).orElseThrow();
        Freno freno = accesos.ultimoFreno(dsl, id).orElseThrow();
        OffsetDateTime ahora = ahora();
        Situacion situacion = firmeza.de(dsl, e, ahora);
        if (situacion == Situacion.FIRME || situacion == Situacion.TERMINADO) {
            return;
        }
        restricciones.levantarPorFreno(dsl, e, freno.desde(), ctx, ahora);
        if (freno.hasta().isEmpty()) {
            if (consumidos.registrar(
                    dsl, id, "garantia.plazo-frenado." + freno.desde().toInstant())) {
                anotar(
                        dsl,
                        id,
                        freno.sinAcceso()
                                ? "La persona no puede entrar a su cuenta: su plazo queda frenado"
                                : "La persona tiene la cuenta suspendida y no puede pagar: su plazo queda frenado",
                        ahora);
            }
        } else if (avisos.alRecuperarElAcceso(dsl, e, freno.hasta().get(), ctx)) {
            anotar(dsl, id, alVolver(situacion, freno), ahora);
        }
    }

    private static String alVolver(Situacion situacion, Freno freno) {
        if (!situacion.puedeResponder()) {
            return "La persona recupero su cuenta: se le avisa que se rechazo su apelacion, y rige desde que conste";
        }
        return "SUSPENDIDA".equals(freno.porque())
                ? "La persona recupero su cuenta: su plazo sigue con los dias que le quedaban"
                : "La persona recupero su cuenta: su plazo empieza de nuevo con otro aviso";
    }

    private void anotar(DSLContext dsl, UUID id, String motivo, OffsetDateTime ahora) {
        String estado = expedientes.estadoCorriente(dsl, id);
        expedientes.registrarTransicion(dsl, id, estado, estado, motivo, null, null, true, ahora);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
