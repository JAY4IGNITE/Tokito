FROM node:22-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --omit=dev
COPY src ./src
ENV DATA_DIR=/data HOSTS_FILE=/data/hosts.blocked
VOLUME /data
EXPOSE 8443
CMD ["node", "src/index.js"]
