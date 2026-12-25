package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.PosicionAlRetirarse;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-65 · Retirarse de un grupo.
 *
 * <p>El numero exacto se calcula y se **muestra antes de confirmar**, con su
 * desglose. Un retiro donde el monto aparece despues es un retiro que alguien va a
 * discutir, y con razon.
 *
 * <p>Los importes vienen de afuera —lo aportado y la deuda viven en
 * `nucleo-financiero` y `garantia`— porque este servicio no lee esos esquemas
 * (invariante 11). Lo que aporta `grupos` es la decision: quien debe a quien.
 */
@Service
public class CU65Retirarse {

    private final Datos datos;
    private final RetiroRepositorio retiros;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU65Retirarse(Datos datos, RetiroRepositorio retiros, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.retiros = retiros;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /**
     * H3.S4.M4 · el retiro voluntario se resuelve solo, sin persona y sin quedar en {@code PENDIENTE} para siempre.
     *
     * <ul>
     *   <li><b>Quien debe</b> (ya cobro y le faltan aportes, o aporto menos de lo que debe) no se retira: se rechaza
     *       con el monto y el camino (saldar o traspasar el cupo). Dejarlo irse seria que el grupo le cubra lo que
     *       falta.
     *   <li><b>Sin nada que liquidar a futuro</b> (el grupo no arranco, o la posicion es neutra): sale al instante y se
     *       le devuelve lo aportado.
     *   <li><b>Quien no cobro</b> en un grupo en curso: deja el cupo libre ya (para el reemplazo) y recupera lo aportado
     *       —cuotas y fondo— AL CIERRE DEL CICLO, cuando {@link #liquidarAlCierre} lo salda.
     * </ul>
     */
    @Transactional
    public SalidaRetiro solicitar(EntradaRetiro entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            // Un companero tambien ve esta fila (R-GRP, alias): que sea SUYA se comprueba, no se deduce de que se vea.
            if (!retiros.esSuParticipante(dsl, entrada.participanteId(), ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(65, 1), "Ese participante no existe.");
            }
            String estado = retiros.estadoDelParticipante(dsl, entrada.participanteId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(65, 1), "Ese participante no existe."));
            if (!"ACTIVO".equals(estado)) {
                throw new ErrorDeNegocio(CodigoError.de(65, 1), "Ese participante ya no esta activo en el grupo.");
            }

            // Como sistema: la persona lee sus turnos y no los escribe, y tomar la fila exige poder escribirla.
            // Despues de los turnos, su propia fila: dos pedidos a la vez pasan de a uno y el segundo ya la ve
            // retirada.
            boolean sigueActivo = Datos.comoSistema(dsl, () -> {
                retiros.tomarSusTurnos(dsl, entrada.participanteId());
                return retiros.tomarSiSigueActivo(dsl, entrada.participanteId());
            });
            if (!sigueActivo) {
                throw new ErrorDeNegocio(CodigoError.de(65, 1), "Ese participante ya no esta activo en el grupo.");
            }
            var ciclo = retiros.cicloDe(dsl, entrada.participanteId(), entrada.aportesLeidosEn());
            boolean arranco = ciclo.arranco();
            // Mientras su turno se esta entregando no se sabe si es acreedor o deudor: la plata puede estar saliendo
            // ahora.
            if (ciclo.suTurnoEstaEnCurso()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(65, 4),
                        "Tu turno esta en curso: espera a que se entregue para pedir tu retiro.");
            }
            // Un periodo recien abierto cuyas cuotas aportes todavia no tenia: no figuran en ningun lado y se iria sin
            // deberlas.
            if (ciclo.cuotasSinConfirmar()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(65, 5),
                        "Acaba de abrir un periodo y todavia se estan registrando las cuotas: proba de nuevo mas tarde.");
            }
            // Cambio el dia entre que aportes contesto y ahora: puede haber vencido una cuota que no figura.
            if (!entrada.aportesLeidosEn()
                    .atZoneSameInstant(Reloj.ZONA)
                    .toLocalDate()
                    .equals(ahora.atZoneSameInstant(Reloj.ZONA).toLocalDate())) {
                throw new ErrorDeNegocio(CodigoError.de(65, 5), "Tus cuotas se estan actualizando: proba de nuevo.");
            }
            // Quien ya cobro tiene su propia respuesta mas abajo, con todo lo que le falta aportar.
            if (!ciclo.yaCobro()
                    && entrada.vencido()
                            .esMayorQue(Dinero.cero(entrada.vencido().moneda()))) {
                throw new ErrorDeNegocio(
                        CodigoError.de(65, 6),
                        "Tenes una cuota vencida en este grupo: pagala para poder salir.",
                        Map.of(
                                "monto", entrada.vencido().monto().toPlainString(),
                                "moneda", entrada.vencido().moneda().name()));
            }
            PosicionAlRetirarse posicion = PosicionAlRetirarse.calcular(
                    ciclo.yaCobro(),
                    arranco,
                    entrada.totalAportado(),
                    entrada.deudaVigente(),
                    entrada.aportesRestantesDelCiclo().mas(porAbrir(ciclo, entrada)));

            if (posicion.exigePlanDePago()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(65, 2),
                        "Todavia tenes un saldo pendiente: salda lo que debes o traspasa tu cupo antes de retirarte.",
                        Map.of(
                                "monto", posicion.monto().monto().toPlainString(),
                                "moneda", posicion.monto().moneda().name()));
            }

            boolean inmediato = posicion.momentoDeLiquidacion() == PosicionAlRetirarse.Momento.INMEDIATO;
            UUID solicitud = retiros.solicitar(
                    dsl,
                    entrada.participanteId(),
                    entrada.motivo(),
                    posicion.tipo().name(),
                    posicion.tipo() == PosicionAlRetirarse.Tipo.ACREEDORA && arranco,
                    posicion.monto().monto(),
                    ahora);
            // La persona LEE su fila de participante y no la escribe (politica de fila): la salida la escribe el
            // servicio como
            // sistema. Con su propia sesion el UPDATE cambiaba CERO filas sin avisar: seguia ACTIVO, con el cupo ya
            // libre
            // y la liquidacion emitida (ADR-093). Si no cambia exactamente una, no hay retiro.
            boolean salio = Datos.comoSistema(
                    dsl, () -> retiros.retirar(dsl, entrada.participanteId(), entrada.motivo(), ahora));
            if (!salio) {
                throw new ErrorDeNegocio(CodigoError.de(65, 1), "Ese participante ya no esta activo en el grupo.");
            }
            UUID traza = UUID.fromString(ctx.traza().id());
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "grupos.participante_retirado",
                            "participante",
                            entrada.participanteId(),
                            Map.of(
                                    "solicitudId",
                                    solicitud.toString(),
                                    "posicion",
                                    posicion.tipo().name()),
                            traza));
            if (inmediato) {
                retiros.marcarLiquidada(dsl, solicitud);
                emitirLiquidacion(dsl, solicitud, entrada.participanteId(), posicion, traza);
            }
            return new SalidaRetiro(solicitud, posicion);
        });
    }

    /**
     * Al cerrarse el ciclo del grupo, salda los retiros que quedaron esperando: cada uno pasa a {@code APROBADA} y
     * emite {@code grupos.retiro_liquidado}. La precondicion va en la escritura (solo si sigue {@code PENDIENTE}), asi
     * que un reintento, otra replica o dos vueltas seguidas no liquidan dos veces (regla 96.3.2).
     *
     * @return cuantos retiros se saldaron
     */
    @Transactional
    public int liquidarAlCierre(int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            int saldados = 0;
            for (var pendiente : retiros.pendientesDeGruposCerrados(dsl, limite)) {
                if (!retiros.marcarLiquidada(dsl, pendiente.solicitudId())) {
                    continue; // otro la saldo entre la lectura y la escritura
                }
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "grupos.retiro_liquidado",
                                "solicitud_retiro",
                                pendiente.solicitudId(),
                                Map.of(
                                        "grupoId", pendiente.grupoId().toString(),
                                        "participanteId",
                                                pendiente.participanteId().toString(),
                                        "posicion", "ACREEDORA",
                                        "monto", pendiente.monto().toPlainString(),
                                        "moneda", pendiente.moneda(),
                                        "momento", PosicionAlRetirarse.Momento.AL_CIERRE_DEL_CICLO.name()),
                                UUID.fromString(ctx.traza().id())));
                saldados++;
            }
            return saldados;
        });
    }

    /** Las cuotas de los periodos que no abrieron: quien ya cobro las debe igual. En otra moneda no se suman (91.1.2). */
    private static Dinero porAbrir(RetiroRepositorio.Ciclo ciclo, EntradaRetiro entrada) {
        var moneda =
                bo.aportaya.plataforma.dominio.Moneda.valueOf(ciclo.moneda().trim());
        if (ciclo.porAbrir().signum() > 0
                && moneda != entrada.aportesRestantesDelCiclo().moneda()) {
            throw new IllegalStateException("Los aportes y el grupo tienen monedas distintas: no se calcula el retiro");
        }
        return ciclo.porAbrir().signum() == 0
                ? Dinero.cero(entrada.aportesRestantesDelCiclo().moneda())
                : Dinero.de(
                        ciclo.porAbrir()
                                .setScale(2, java.math.RoundingMode.UNNECESSARY)
                                .toPlainString(),
                        moneda);
    }

    private void emitirLiquidacion(
            org.jooq.DSLContext dsl, UUID solicitud, UUID participanteId, PosicionAlRetirarse posicion, UUID traza) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "grupos.retiro_liquidado",
                        "solicitud_retiro",
                        solicitud,
                        Map.of(
                                "grupoId", retiros.grupoDe(dsl, participanteId).toString(),
                                "participanteId", participanteId.toString(),
                                "posicion", posicion.tipo().name(),
                                "monto", posicion.monto().monto().toPlainString(),
                                "moneda", posicion.monto().moneda().name(),
                                "momento", posicion.momentoDeLiquidacion().name()),
                        traza));
    }

    /** {@code aportesLeidosEn}: el instante ANTES de preguntarle a {@code aportes}; lo confirmado despues no esta incluido. */
    public record EntradaRetiro(
            UUID participanteId,
            String motivo,
            OffsetDateTime aportesLeidosEn,
            Dinero totalAportado,
            Dinero deudaVigente,
            Dinero vencido,
            Dinero aportesRestantesDelCiclo) {}

    public record SalidaRetiro(UUID solicitudId, PosicionAlRetirarse posicion) {}
}
