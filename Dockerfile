# syntax=docker/dockerfile:1
#
# One image, two processes:
#   - the Java retrieval engine (feature index + similarity search) on 127.0.0.1:8080
#   - the Next.js frontend on 0.0.0.0:3000, which proxies /api and /img to the engine
#
# The dataset is downloaded and the feature index + evaluation are computed at
# build time, so the container starts serving immediately.

# ---------- 1. engine: compile, fetch dataset, index, evaluate ----------
FROM eclipse-temurin:21-jdk AS engine
RUN apt-get update \
 && apt-get install -y --no-install-recommends git ca-certificates \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /app/engine
COPY backend/ ./
RUN sh build.sh
# Wang / Corel-1K: 1,000 JPEGs in 10 classes (labels are in the file names)
RUN git clone --depth 1 https://github.com/BuenoZ/Wang.git /tmp/wang \
 && mkdir -p data \
 && mv /tmp/wang/img data/wang \
 && rm -rf /tmp/wang
RUN java -Djava.awt.headless=true -jar mmr.jar index --data data/wang --index index.bin \
 && java -Djava.awt.headless=true -jar mmr.jar evaluate --index index.bin --out results --no-figures

# ---------- 2. web: build the Next.js standalone server ----------
FROM node:22-bookworm-slim AS web
WORKDIR /app/web
ENV NEXT_TELEMETRY_DISABLED=1
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ---------- 3. runtime ----------
FROM node:22-bookworm-slim
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    JAVA_HOME=/opt/java/openjdk \
    PATH=/opt/java/openjdk/bin:$PATH \
    PORT=3000 \
    HOSTNAME=0.0.0.0
COPY --from=eclipse-temurin:21-jre /opt/java/openjdk /opt/java/openjdk

WORKDIR /app
COPY --from=engine /app/engine/mmr.jar     engine/mmr.jar
COPY --from=engine /app/engine/index.bin   engine/index.bin
COPY --from=engine /app/engine/results     engine/results
COPY --from=engine /app/engine/data/wang   engine/data/wang
COPY --from=web /app/web/.next/standalone  web/
COPY --from=web /app/web/.next/static      web/.next/static
COPY --from=web /app/web/public            web/public
COPY start.sh /app/start.sh

RUN chmod +x /app/start.sh && chown -R node:node /app
USER node

EXPOSE 3000
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:3000/api/meta').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"

CMD ["/app/start.sh"]
