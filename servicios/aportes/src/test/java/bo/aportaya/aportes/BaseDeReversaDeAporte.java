package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.TransaccionReversada;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReversaDePagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * P-22 · el escenario de las pruebas de la reversa CU-14 de un aporte: el pago se cobra de verdad con
 * {@code CU21CobrarAporte}; el evento {@code transaccion_reversada} es un doble de contrato (el sobre del pacto
 * {@code nucleo-financiero-aportes-transaccion-reversada.json}). El contra-asiento del mayor lo escribe {@code nucleo} y no
 * se ejercita aca.
 */
abstract class BaseDeReversaDeAporte extends BaseDeCompensacion {

    /**
     * Un UUID canonico o un digest hexadecimal (32 o mas): identificadores aleatorios que no transportan importes ni
     * datos de persona, pero cuyos digitos pueden coincidir con un importe corto ("437") y volver flaky un
     * {@code doesNotContain}.
     */
    private static final Pattern ID_ALEATORIO = Pattern.compile(
            "\\b(?:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9a-fA-F]{32,})\\b");

    /**
     * El texto con cada identificador aleatorio reemplazado por {@code <id>}: lo que queda es todo lo que podria
     * traer un importe. La ausencia del importe se afirma sobre esto, con los mismos digitos de siempre, asi que la
     * prueba sigue fallando si el importe aparece (como "437", "437.00", 437 o 43700) en cualquier campo que no sea un
     * id. Un id de persona se busca aparte, sobre el texto crudo.
     */
    static String sinIdsAleatorios(String texto) {
        return ID_ALEATORIO.matcher(texto).replaceAll("<id>");
    }

    protected CU14RevertirAporte revertirCU(Reloj reloj) {
        return revertirCU(reloj, new AuditoriaRepositorio());
    }

    protected CU14RevertirAporte revertirCU(Reloj reloj, AuditoriaRepositorio auditoria) {
        return revertirCU(reloj, auditoria, new ObligacionRepositorio());
    }

    protected CU14RevertirAporte revertirCU(
            Reloj reloj, AuditoriaRepositorio auditoria, ObligacionRepositorio obligaciones) {
        return new CU14RevertirAporte(
                new Datos(dsl),
                new PagoRepositorio(),
                new ReversaDePagoRepositorio(),
                obligaciones,
                consumidos,
                auditoria,
                new Outbox("aportes"),
                BaseDeCalendario.mora(reloj),
                reloj);
    }

    protected CU14RevertirAporte.Salida revertir(TransaccionReversada r) {
        return revertirCon(r, Reloj.delSistema());
    }

    protected CU14RevertirAporte.Salida revertirCon(TransaccionReversada r, Reloj reloj) {
        return transaccion.execute(t -> revertirCU(reloj).procesar(r));
    }

    /** El reverso de un aporte de {@code monto} BOB sobre la obligacion, con una original y un evento nuevos. */
    protected TransaccionReversada reverso(UUID obligacion, String monto) {
        return reversoDe(UUID.randomUUID(), obligacion, monto);
    }

    protected TransaccionReversada reversoDe(UUID original, UUID obligacion, String monto) {
        return new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                original,
                "OBLIGACION_APORTE",
                obligacion,
                bob(monto),
                Optional.empty());
    }

    /** El reverso como lo publica {@code nucleo} hoy: dice que pago devolvio. */
    protected TransaccionReversada reversoDelPago(UUID pago, UUID obligacion, String monto) {
        return new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "OBLIGACION_APORTE",
                obligacion,
                bob(monto),
                Optional.of(pago));
    }

    /** Reloj parado al mediodia (La Paz) de un dia dado: el borde del fin de gracia no depende de la hora de la corrida. */
    protected Reloj elDia(LocalDate dia) {
        return Reloj.fijo(dia.atTime(12, 0).atZone(Reloj.ZONA).toInstant());
    }

    protected LocalDate finDeGraciaDe(UUID obligacion) {
        return dslFixtura
                .fetchOne("SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0, LocalDate.class);
    }

    protected int marcasDeLaOriginal(UUID original) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_consumido WHERE consumidor = ? AND id_evento = ?",
                "aportes.transacciones-reversadas.original",
                UUID.nameUUIDFromBytes(("transaccion-reversada:" + original).getBytes(StandardCharsets.UTF_8)));
    }
}
