# syntax=docker/dockerfile:1
# OpenWA-OTP (MIT) para el código del celular (ADR-100). Se construye SOLO en GitHub Actions
# (.github/workflows/pasarela-whatsapp.yml), que deja en `fuente/` el commit fijado.
FROM node:24-bookworm-slim@sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202 AS construir
RUN apt-get update && apt-get install -y --no-install-recommends patch && rm -rf /var/lib/apt/lists/* \
 && npm install -g pnpm@9.15.9
WORKDIR /app
COPY fuente/package.json fuente/pnpm-lock.yaml ./
# Con su lockfile y sin ningún script de instalación de las dependencias.
RUN pnpm install --frozen-lockfile --ignore-scripts
COPY fuente/ ./
COPY aportaya.patch /tmp/aportaya.patch
RUN patch -p1 --fuzz=0 < /tmp/aportaya.patch && pnpm run build && pnpm prune --prod --ignore-scripts

FROM node:24-bookworm-slim@sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202
ENV NODE_ENV=production
WORKDIR /app
COPY --from=construir /app/package.json /app/LICENSE ./
COPY --from=construir /app/node_modules ./node_modules
COPY --from=construir /app/src ./src
COPY --from=construir /app/dist ./dist
COPY entrada.mjs ./
# Los volúmenes nombrados heredan este dueño la primera vez.
RUN mkdir -p data auth_info && chown node:node data auth_info && chmod 700 data auth_info
USER node
EXPOSE 3000
HEALTHCHECK --interval=30s --timeout=5s --retries=3 --start-period=30s \
  CMD ["node", "-e", "fetch('http://127.0.0.1:3000/health').then(r=>process.exit(r.ok?0:1),()=>process.exit(1))"]
CMD ["node", "entrada.mjs"]
