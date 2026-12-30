package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.InformeDeAccesos.Fila;
import bo.aportaya.identidad.dominio.InformeDeAccesos.Seccion;
import bo.aportaya.identidad.infraestructura.InformeDeAccesosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-08 · Informe de accesos (GU-08, decision P-6): accesos vivos, los que vencen dentro del horizonte (7 dias
 * por omision, configurable) y los operadores con rol GLOBAL que todavia no tienen TOTP confirmado — esos no
 * entran (R-SEG-10) y el informe los separa para que alguien los persiga.
 */
@Service
public class CU08InformeDeAccesos {

    private final Datos datos;
    private final InformeDeAccesosRepositorio informe;
    private final Reloj reloj;
    private final Duration horizonte;
    private final Duration sinUso;

    public CU08InformeDeAccesos(
            Datos datos,
            InformeDeAccesosRepositorio informe,
            Reloj reloj,
            @Value("${identidad.accesos.horizonte-por-vencer:P7D}") Duration horizonte,
            // D-6 (provisorio, lo confirma Cumplimiento): sin uso a los 30 dias.
            @Value("${identidad.accesos.sin-uso:P30D}") Duration sinUso) {
        this.datos = datos;
        this.informe = informe;
        this.reloj = reloj;
        this.horizonte = horizonte;
        this.sinUso = sinUso;
    }

    public record Pagina(
            Seccion seccion,
            OffsetDateTime generadoEn,
            List<Fila> filas,
            int pagina,
            int limite,
            int total,
            int totalPaginas) {}

    /**
     * D9 (H7.S5.M2 fila 12): el informe lista a varias personas (operadores); deja UNA fila de rastro por persona
     * listada, en la misma transaccion (por eso ya no es de solo lectura). Sin origen no se lee.
     */
    @Transactional
    public Pagina ejecutar(Seccion seccion, int pagina, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        OffsetDateTime hasta = ahora.plus(horizonte);
        return datos.conContexto(ctx, dsl -> {
            int total = informe.contar(dsl, seccion, ahora, hasta, ahora.minus(sinUso));
            List<Fila> filas =
                    informe.pagina(dsl, seccion, ahora, hasta, ahora.minus(sinUso), (pagina - 1) * limite, limite);
            filas.stream()
                    .map(f -> f.usuarioId())
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            "FICHA_PARTICIPANTE",
                            "CU-08: informe de accesos de operadores (ACCESOS_ADMINISTRAR)",
                            ipOrigen,
                            ahora));
            int totalPaginas = total == 0 ? 0 : (total + limite - 1) / limite;
            return new Pagina(seccion, ahora, filas, pagina, limite, total, totalPaginas);
        });
    }
}
