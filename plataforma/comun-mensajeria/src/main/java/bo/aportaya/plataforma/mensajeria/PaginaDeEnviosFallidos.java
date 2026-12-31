package bo.aportaya.plataforma.mensajeria;

import java.util.List;

/** CU-191 · Una pagina, los mas viejos primero. La siguiente se pide con el identificador del ultimo. */
public record PaginaDeEnviosFallidos(List<EnvioFallido> envios, boolean hayMas) {}
