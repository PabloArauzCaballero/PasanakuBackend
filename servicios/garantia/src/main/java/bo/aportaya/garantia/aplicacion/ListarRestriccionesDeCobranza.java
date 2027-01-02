package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.DeudaDeLaPersona;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza.Fila;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-27 · las restricciones de cobranza vigentes, con la deuda viva de cada persona. */
@Service
public class ListarRestriccionesDeCobranza {

    private final Datos datos;
    private final RestriccionesDeCobranza restricciones;
    private final DeudaDeLaPersona deudas;
    private final Reloj reloj;

    public ListarRestriccionesDeCobranza(
            Datos datos, RestriccionesDeCobranza restricciones, DeudaDeLaPersona deudas, Reloj reloj) {
        this.datos = datos;
        this.restricciones = restricciones;
        this.deudas = deudas;
        this.reloj = reloj;
    }

    /** D9: una fila de rastro por persona leida, en la misma transaccion. */
    @Transactional
    public Pagina ejecutar(int pagina, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var filas = restricciones.vigentes(dsl, ctx.usuarioId(), ahora, limite, (pagina - 1) * limite);
            filas.stream()
                    .map(Fila::usuarioId)
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            "HISTORIAL_PAGOS",
                            "CU-27: restricciones de cobranza vigentes (COBRANZA_GESTIONAR)",
                            ipOrigen,
                            ahora));
            return new Pagina(
                    filas.stream()
                            .map(f -> restringido(f, deudas.de(dsl, f.usuarioId(), f.restriccionId())))
                            .toList(),
                    restricciones.contar(dsl, ctx.usuarioId(), ahora));
        });
    }

    private static Restringido restringido(Fila f, DeudaDeLaPersona.Resumen deuda) {
        return new Restringido(
                f.restriccionId(),
                f.usuarioId(),
                f.codigoExpediente(),
                f.nivel(),
                f.motivo(),
                f.incluidoEn(),
                f.vigenteHasta(),
                deuda.viva(),
                deuda.castigada(),
                deuda.sinConfirmar());
    }

    public record Restringido(
            UUID restriccionId,
            UUID usuarioId,
            String codigoExpediente,
            String nivel,
            String motivo,
            OffsetDateTime incluidoEn,
            OffsetDateTime vigenteHasta,
            List<Dinero> deudaViva,
            List<Dinero> deudaCastigada,
            boolean deudaSinConfirmar) {}

    public record Pagina(List<Restringido> items, long total) {}
}
