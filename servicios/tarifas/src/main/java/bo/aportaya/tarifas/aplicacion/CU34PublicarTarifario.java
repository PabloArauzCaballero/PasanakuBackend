package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.dominio.EntradaEnVigencia;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-34 · Publicar un tarifario nuevo con preaviso.
 *
 * <p>Un incremento **no entra en vigencia sin preaviso cumplido** (R-TAR-08). Es la
 * unica diferencia real entre subir un precio y cobrarle de sorpresa a alguien que ya
 * no puede irse sin perder lo que puso en el pasanaku.
 *
 * <p>El anterior no se borra: pasa a SUSTITUIDO con su vigencia cerrada (R-TAR-01,
 * R-TAR-02). Poder decir que se cobraba en una fecha pasada es lo unico que responde
 * un reclamo de hace seis meses.
 */
@Service
public class CU34PublicarTarifario {

    private final Datos datos;
    private final CambioTarifarioRepositorio tarifarios;
    private final Outbox outbox;
    private final Reloj reloj;
    private final boolean preavisoDesdeConstancia;
    private final RelevoDeTarifario relevo;

    /**
     * {@code preavisoDesdeConstancia}: apagado, el preaviso corre desde la publicacion. Se enciende recien cuando
     * notificaciones envie el aviso y confirme que llego: sin ese envio, ningun aumento entraria en vigencia.
     */
    public CU34PublicarTarifario(
            Datos datos,
            CambioTarifarioRepositorio tarifarios,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.tarifas.preaviso-desde-constancia:false}") boolean preavisoDesdeConstancia) {
        this.preavisoDesdeConstancia = preavisoDesdeConstancia;
        this.datos = datos;
        this.tarifarios = tarifarios;
        this.outbox = outbox;
        this.reloj = reloj;
        this.relevo = new RelevoDeTarifario(tarifarios);
    }

    @Transactional
    public SalidaPublicacion publicar(EntradaPublicacion entrada, ContextoSesion ctx) {
        return publicar(entrada, null, ctx);
    }

    /**
     * Con {@code clave} (la cabecera {@code Idempotency-Key}, contrato 2.1.0), un reintento devuelve la version ya
     * publicada: no clona otra ni emite otro evento. Sin clave se comporta como siempre.
     */
    @Transactional
    public SalidaPublicacion publicar(EntradaPublicacion entrada, UUID clave, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            String claveTexto = clave == null ? null : clave.toString();
            if (claveTexto != null) {
                // Dos reintentos simultaneos se serializan aca; el indice unico es la red de abajo.
                dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "tarifario-clave:" + claveTexto);
                var previa = tarifarios.porClave(dsl, claveTexto);
                if (previa.isPresent()) {
                    var t = previa.get();
                    var cambio = tarifarios
                            .cambioDe(dsl, t.id())
                            .orElseThrow(() -> new ErrorDeNegocio(
                                    CodigoError.de(34, 3), "Ese tarifario no tiene expediente de cambio."));
                    return new SalidaPublicacion(
                            t.id(), cambio.id(), t.version(), t.estado(), t.vigenteDesde(), cambio.requierePreaviso());
                }
            }
            var base = tarifarios
                    .ver(dsl, entrada.tarifarioBaseId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(34, 2), "Ese tarifario no existe."));

            // AP-CU34-07 (contract 5.2.0): one successor per base. Without this, a second publish from the same base
            // hits uq_tarifario_version_codigo as a constraint error instead of a business rule. The lock per code
            // serializes two publishes with different keys; the unique index stays as the net below.
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "tarifario-codigo:" + base.codigo());
            var posterior = tarifarios.posteriorA(dsl, base.codigo(), base.version());
            if (posterior.isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(34, 7),
                        "Ya existe la version " + posterior.get().version() + " ("
                                + posterior.get().estado() + ") de este tarifario: se publica desde la ultima.");
            }

            // Regla 91.1.2: el delta estimado esta en la moneda del tarifario base, que es la que hereda la version
            // nueva. La moneda de la entrada es opcional; si llega y es otra, se rechaza ANTES de escribir: guardar
            // un delta en USD como si fuera de un tarifario en BOB es un numero que miente.
            if (entrada.moneda() != null && !entrada.moneda().equals(base.monedaBase())) {
                throw new MonedaQueNoCoincide(
                        "moneda",
                        "La moneda del delta (" + entrada.moneda() + ") no es la del tarifario base ("
                                + base.monedaBase() + ").");
            }

            // AP-CU34-03 · R-LIC-03: toda politica vigente tiene acta de aprobacion.
            // Un tarifario sin acta es un precio que alguien puso solo.
            if (entrada.actaComite() == null || entrada.actaComite().isBlank()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(34, 3), "No se publica un tarifario sin acta de aprobacion del comite.");
            }

            boolean requierePreaviso = EntradaEnVigencia.exigePreaviso(entrada.tipoCambio());
            // R-TAR-08: un preaviso de cero dias no avisa. El minimo en dias no esta definido: lo decide el dueno.
            if (requierePreaviso && entrada.diasPreaviso() <= 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(34, 1), "Un incremento o un concepto nuevo lleva al menos un dia de preaviso.");
            }
            // Una reduccion puede entrar sin preaviso, pero igual se publica y se
            // registra: bajar el precio sin decirlo tambien deja al usuario sin saber
            // que le cobran.
            int dias = requierePreaviso ? entrada.diasPreaviso() : 0;
            var vigencia = new EntradaEnVigencia(ahora, dias, requierePreaviso);

            UUID nuevoId = tarifarios.clonar(dsl, base, entrada.nombre(), dias, vigencia.momento(), claveTexto);
            UUID cambioId = tarifarios.registrarCambio(
                    dsl,
                    base.id(),
                    nuevoId,
                    entrada.aprobadoPor(),
                    entrada.tipoCambio(),
                    requierePreaviso,
                    dias,
                    entrada.permiteRescisionSinCosto());

            tarifarios.guardarSimulacion(
                    dsl,
                    nuevoId,
                    ctx.usuarioId(),
                    entrada.escenarioJson(),
                    entrada.resultadoJson(),
                    entrada.deltaIngresoEstimado(),
                    entrada.usuariosImpactados(),
                    ahora);

            tarifarios.publicar(
                    dsl,
                    nuevoId,
                    entrada.urlPublicacion(),
                    entrada.hashDocumento(),
                    entrada.aprobadoPor(),
                    entrada.actaComite(),
                    ahora);
            if (requierePreaviso && preavisoDesdeConstancia) {
                // El preaviso no corre desde aca: corre desde que consta que la gente tiene el aviso
                // (AvisoDeTarifario).
                tarifarios.anotarPublicacion(dsl, cambioId, entrada.canalAviso(), ahora);
            } else {
                tarifarios.anotarAviso(dsl, cambioId, entrada.canalAviso(), entrada.usuariosImpactados(), ahora);
            }
            tarifarios.cambiarEstado(dsl, nuevoId, "BORRADOR", "EN_PREAVISO");

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "tarifas.tarifario_en_preaviso",
                            "tarifario",
                            nuevoId,
                            Map.of(
                                    "tarifarioId", nuevoId.toString(),
                                    "codigo", base.codigo(),
                                    "version", Integer.toString(base.version() + 1),
                                    "entraEnVigencia", vigencia.momento().toString(),
                                    "diasPreaviso", Integer.toString(dias)),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaPublicacion(
                    nuevoId, cambioId, base.version() + 1, "EN_PREAVISO", vigencia.momento(), requierePreaviso);
        });
    }

    /**
     * Cumplido el preaviso, el nuevo entra y el anterior queda SUSTITUIDO.
     *
     * <p>Si puede entrar lo decide **la base** ({@code tg_tarifario_preaviso}). Se pregunta
     * tambien aca, a la misma funcion, para que sea una regla de negocio con su mensaje y
     * no un error 500 con el nombre de un trigger.
     */
    @Transactional
    public SalidaVigencia ponerVigente(UUID tarifarioNuevoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            tarifarios.tomar(dsl, tarifarioNuevoId);
            var nuevo = tarifarios
                    .ver(dsl, tarifarioNuevoId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(34, 2), "Ese tarifario no existe."));
            // AP-CU34-02 · R-TAR-02.
            if ("VIGENTE".equals(nuevo.estado()) || "SUSTITUIDO".equals(nuevo.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(34, 2),
                        "Un tarifario " + nuevo.estado() + " es inmutable: hay que crear una version nueva.");
            }
            // AP-CU34-08 · R-TAR-30: quien lo publico no lo pone en vigencia. La base lo vuelve a exigir.
            UUID publicadoPor = tarifarios.publicadoPor(dsl, tarifarioNuevoId);
            if (publicadoPor == null || publicadoPor.equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(34, 8),
                        "El tarifario lo pone en vigencia otra persona: quien lo publico no puede.");
            }

            // AP-CU34-09 · R-TAR-30: quien lo publico no lo pone en vigencia. La base lo vuelve a exigir.
            UUID publicadoPor = tarifarios.publicadoPor(dsl, tarifarioNuevoId);
            if (publicadoPor == null || publicadoPor.equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(34, 9), "El tarifario lo pone en vigencia otra persona: quien lo publico no puede.");
            }

            if (tarifarios.cambioDe(dsl, tarifarioNuevoId).isEmpty()) {
                throw new ErrorDeNegocio(CodigoError.de(34, 3), "Ese tarifario no tiene expediente de cambio.");
            }
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "tarifario-codigo:" + nuevo.codigo());
            // Despues de esperar: con la hora de antes, la que rige se cerraria antes que la que acaba de cerrarse.
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            relevo.hacer(dsl, nuevo, ctx.usuarioId(), ahora);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "tarifas.tarifario_vigente",
                            "tarifario",
                            tarifarioNuevoId,
                            Map.of("codigo", nuevo.codigo(), "desde", ahora.toString()),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaVigencia(tarifarioNuevoId, "VIGENTE", ahora);
        });
    }

    public record EntradaPublicacion(
            UUID tarifarioBaseId,
            String nombre,
            String tipoCambio,
            int diasPreaviso,
            UUID aprobadoPor,
            String actaComite,
            String urlPublicacion,
            String hashDocumento,
            String canalAviso,
            boolean permiteRescisionSinCosto,
            String escenarioJson,
            String resultadoJson,
            BigDecimal deltaIngresoEstimado,
            int usuariosImpactados,
            String moneda) {

        /** Sin {@code moneda}: rige la del tarifario base (contrato 1.0.0, la moneda es opcional desde 1.1.0). */
        public EntradaPublicacion(
                UUID tarifarioBaseId,
                String nombre,
                String tipoCambio,
                int diasPreaviso,
                UUID aprobadoPor,
                String actaComite,
                String urlPublicacion,
                String hashDocumento,
                String canalAviso,
                boolean permiteRescisionSinCosto,
                String escenarioJson,
                String resultadoJson,
                BigDecimal deltaIngresoEstimado,
                int usuariosImpactados) {
            this(
                    tarifarioBaseId,
                    nombre,
                    tipoCambio,
                    diasPreaviso,
                    aprobadoPor,
                    actaComite,
                    urlPublicacion,
                    hashDocumento,
                    canalAviso,
                    permiteRescisionSinCosto,
                    escenarioJson,
                    resultadoJson,
                    deltaIngresoEstimado,
                    usuariosImpactados,
                    null);
        }
    }

    public record SalidaPublicacion(
            UUID tarifarioNuevoId,
            UUID cambioId,
            int version,
            String estado,
            OffsetDateTime entraEnVigencia,
            boolean requierePreaviso) {}

    public record SalidaVigencia(UUID tarifarioId, String estado, OffsetDateTime desde) {}
}
