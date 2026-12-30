package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.HuellaDePeticion;
import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SalidaDeDinero;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lo que se guarda para repetir la respuesta de una retencion con la misma clave: el id y la vigencia.
 *
 * <p>Carril G (hallado con cuatro envios simultaneos de la misma clave): la repeticion releia la retencion de
 * {@code retencion_saldo}, y esa tabla solo la ve el rol privilegiado o el sistema (la politica de fila). Para el titular, que
 * es quien reintenta, la fila «no existia» y el reintento terminaba en 500 en vez de devolver la retencion que el original
 * ya habia creado. Con el id y la vigencia guardados, la repeticion no necesita releer la tabla: los saldos se leen de la
 * billetera, que si es del titular.
 */
final class CuerpoDeRetencion {

    private static final ObjectMapper JSON = new ObjectMapper();

    private CuerpoDeRetencion() {}

    record Guardado(UUID retencionId, OffsetDateTime expiraEn) {}

    static String escribir(UUID retencionId, OffsetDateTime expiraEn) {
        var cuerpo = JSON.createObjectNode().put("retencionId", retencionId.toString());
        if (expiraEn != null) {
            cuerpo.put("expiraEn", expiraEn.toString());
        }
        return cuerpo.toString();
    }

    static Guardado leer(String cuerpoGuardado) {
        try {
            JsonNode nodo = JSON.readTree(cuerpoGuardado);
            String expira = nodo.path("expiraEn").asText("");
            return new Guardado(
                    UUID.fromString(nodo.path("retencionId").asText()),
                    expira.isEmpty() ? null : OffsetDateTime.parse(expira));
        } catch (IOException | IllegalArgumentException ilegible) {
            throw new IllegalStateException("La respuesta guardada de la retencion no se puede leer", ilegible);
        }
    }

    static CU13RetenerSaldo.SalidaRetencion respuesta(
            String cuerpo, bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta cuenta) {
        var guardado = leer(cuerpo);
        return new CU13RetenerSaldo.SalidaRetencion(
                guardado.retencionId(), cuenta.disponible(), cuenta.retenido(), guardado.expiraEn());
    }

    /**
     * La huella de la peticion. El socio entra SOLO cuando viene (MKT Ola 2): una retencion de 1.9.0 reintentada con su
     * misma clave conserva la huella que ya tenia guardada, y la misma clave con otro socio es otra peticion.
     */
    static String huella(CU13RetenerSaldo.EntradaRetencion e) {
        Object[] base = {
            e.cuentaBilleteraId(),
            e.monto(),
            e.motivo(),
            e.transaccionOrigenId(),
            e.referenciaTipo(),
            e.referenciaId(),
            e.expiraEn()
        };
        if (e.socioComercialId().isEmpty()) {
            return HuellaDePeticion.de(base);
        }
        Object[] conSocio = java.util.Arrays.copyOf(base, base.length + 1);
        conSocio[base.length] = e.socioComercialId();
        return HuellaDePeticion.de(conSocio);
    }

    /**
     * AP-CU13-05 (MKT Ola 2, CU-148): el socio solo acompaña a la compra en la tienda; con otro motivo no hay venta que
     * acreditarle, y aceptarlo dejaria un {@code porLiberar} del socio que nunca se le paga.
     */
    static void exigirSocioSoloEnCompra(CU13RetenerSaldo.EntradaRetencion e) {
        if (e.socioComercialId().isPresent() && !"COMPRA_A_ALIADO".equals(e.motivo())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 5),
                    "El socio solo acompaña a una retencion COMPRA_A_ALIADO, no a una por " + e.motivo() + ".");
        }
    }

    /** F1.L4.M21: la retencion de un retiro (R-BIL-38) no vence: la cierra su orden. */
    static boolean esDeRetiro(CU13RetenerSaldo.EntradaRetencion e) {
        return e.referenciaTipo()
                .filter(bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio.REFERENCIA_DE_RETIRO::equals)
                .isPresent();
    }

    /** AP-CU13-20 · apartar para gastar es una salida. El retiro lo comprueba CU-11, con su propio codigo. */
    static void exigirQuePuedaGastar(VigenciaDeRetencion.Motivo motivo, CuentaBilleteraRepositorio.Cuenta cuenta) {
        boolean puede = motivo == VigenciaDeRetencion.Motivo.APORTE_PROGRAMADO
                ? SalidaDeDinero.puedePagarCuota(cuenta)
                : SalidaDeDinero.puedeSacar(cuenta);
        if (motivo.esParaGastar() && !puede) {
            throw new ErrorDeNegocio(CodigoError.de(13, 20), SalidaDeDinero.NO_DISPONIBLE);
        }
    }

    /** F1.L4.M21: la retencion de un retiro la crea el retiro; pedirla por el endpoint la dejaria presa, sin orden. */
    static void exigirNoSerDeRetiro(CU13RetenerSaldo.EntradaRetencion e) {
        if (esDeRetiro(e)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 2), "La retencion de un retiro la crea el retiro, no se pide por separado.");
        }
    }

    /**
     * Cuando vence una retencion (AP-CU13-02 si la fecha pedida es del pasado). F1.L4.M21: la de un retiro no vence mientras
     * su orden este viva (R-BIL-38).
     */
    static java.util.Optional<java.time.OffsetDateTime> expiraDe(
            CU13RetenerSaldo.EntradaRetencion e,
            bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.Motivo motivo,
            int diasPorPolitica,
            java.time.OffsetDateTime ahora) {
        try {
            return esDeRetiro(e)
                    ? java.util.Optional.empty()
                    : bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.resolver(
                            motivo, e.expiraEn(), diasPorPolitica, ahora);
        } catch (IllegalArgumentException fechaMala) {
            throw new ErrorDeNegocio(CodigoError.de(13, 2), fechaMala.getMessage());
        }
    }
}
