FROM node:22-bookworm-slim

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates openssl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev && npm cache clean --force
COPY src ./src

RUN mkdir -p /data && chown node:node /data
ENV NODE_ENV=production \
    BRIDGE_DATA_DIR=/data \
    PATH=/app/node_modules/.bin:$PATH
VOLUME /data
USER node
EXPOSE 8787
CMD ["node", "src/main.js"]
