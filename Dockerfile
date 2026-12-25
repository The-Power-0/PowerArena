FROM python:3.12-slim
WORKDIR /app
COPY powerarena /app/powerarena
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 POWERARENA_HOST=0.0.0.0 POWERARENA_PORT=8787 POWERARENA_CONFIG=/config/arena.json
USER 1000:1000
EXPOSE 8787
HEALTHCHECK --interval=30s --timeout=3s CMD ["python","-c","import urllib.request; urllib.request.urlopen('http://127.0.0.1:8787/health', timeout=2).close()"]
CMD ["python","-m","powerarena","serve"]
