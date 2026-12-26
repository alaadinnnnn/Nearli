FROM node:22-slim
WORKDIR /app
COPY server.js ./
ENV PORT=8765
ENV HOST=0.0.0.0
ENV NEARLI_DATA_FILE=/data/nearli-data.json
VOLUME ["/data"]
EXPOSE 8765
CMD ["node", "server.js"]
