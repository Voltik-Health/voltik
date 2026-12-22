# Voltik prediction service (DVT-81). Built by Jenkins on the ARM server:
#   docker build -t voltik-ml:<tag> -f ml/Dockerfile ml
# The trixie tag is pinned on purpose: "python:3.12-slim" moves to a new Debian
# without notice, and trixie no longer ships adduser (useradd is used below).

# --- Stage 1: the locked runtime dependencies only (no pytest, flake8, simglucose)
FROM python:3.12-slim-trixie AS builder

COPY --from=ghcr.io/astral-sh/uv:0.13.8 /uv /bin/uv

WORKDIR /app
ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy

COPY pyproject.toml uv.lock ./
RUN uv sync --frozen --no-dev --no-install-project

# --- Stage 2: minimal runtime, non-root --------------------------------------
FROM python:3.12-slim-trixie AS runtime

# curl: deploy.sh probes /health from inside the container.
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin voltik

WORKDIR /app
ENV PATH="/app/.venv/bin:${PATH}" \
    PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

COPY --from=builder /app/.venv /app/.venv
COPY app ./app
COPY training/__init__.py training/features.py training/evaluate.py ./training/
COPY artifacts/model.joblib ./artifacts/model.joblib

USER voltik
EXPOSE 5000

HEALTHCHECK --interval=15s --timeout=3s --retries=3 \
  CMD ["curl", "-sf", "http://127.0.0.1:5000/health"]

# One process: the model takes ~150 MB and a forecast ~20 ms; the API sends at most 8 at a time.
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "5000", "--no-access-log"]
