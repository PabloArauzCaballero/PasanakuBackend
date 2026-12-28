package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.web.generado.IdentidadApi;
import bo.aportaya.identidad.web.generado.modelo.MiMedidaDeCuenta;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/** CU-134 · la medida sobre la cuenta propia: el titular sale del token y la alcanza una sesion restringida. */
abstract class RutasDeMiMedida implements IdentidadApi {

    private final CU134ConsultarParticipante consulta;
    private final SesionDeLaPeticion sesion;

    protected RutasDeMiMedida(CU134ConsultarParticipante consulta, SesionDeLaPeticion sesion) {
        this.consulta = consulta;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<MiMedidaDeCuenta> consultarMiMedidaDeCuenta() {
        var salida = consulta.laMia(sesion.actual())
                .map(m -> new MiMedidaDeCuenta()
                        .hayMedida(true)
                        .expedienteId(m.expediente().id())
                        // Se recorta otra vez aca: de esta ruta no sale el motivo interno aunque quien la llame lo
                        // traiga.
                        .causal(m.expediente().paraLaTitular(m.textos()).causal())
                        .estado(m.expediente().estado())
                        .descargoHasta(m.expediente().fechaLimiteDescargo())
                        .apelarHasta(m.expediente().fechaLimiteApelacion())
                        .vigenteHasta(m.expediente().vigenteHasta())
                        .descargoPresentado(m.descargoPresentado())
                        .motivo(m.expediente().paraLaTitular(m.textos()).motivo())
                        .textos(TraductorDeMedida.textos(m.textos())))
                .orElseGet(() -> new MiMedidaDeCuenta().hayMedida(false).textos(null));
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(salida);
    }
}
