"""
Registro en PostgreSQL.

La base de datos es opcional: si no hay DATABASE_URL (en el entorno o en el
archivo .env de la raíz del proyecto) o PostgreSQL no responde, todo sigue
funcionando con los archivos de games_data/, como antes. Cuando está disponible
guarda:

  - las partidas del juego 3D, jugada a jugada, y los jugadores con su Elo estimado
  - la evolución del nivel de cada jugador y el resultado de cada ajuste de la red
  - el catálogo de partidas de Lichess y los conjuntos exportados para entrenar
    (ver lichess_catalog.py)
  - los entrenamientos y su acierto por cubo de Elo

Los archivos JSON de games_data/ se siguen escribiendo como respaldo.
"""

from __future__ import annotations

import json
import logging
import os
from contextlib import contextmanager

log = logging.getLogger("ai_chess.db")

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCHEMA_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "schema.sql")
ENV_PATH = os.path.join(ROOT, ".env")


# --------------------------------------------------------------------------
# Configuración
# --------------------------------------------------------------------------

def load_env(path: str = ENV_PATH) -> None:
    """Carga variables KEY=valor de .env sin pisar las que ya existan en el entorno."""
    if not os.path.exists(path):
        return
    with open(path, "r", encoding="utf-8-sig") as handle:
        for line in handle:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            value = value.strip()
            if len(value) >= 2 and value[0] == value[-1] and value[0] in "\"'":
                value = value[1:-1]
            os.environ.setdefault(key.strip(), value)


def database_url() -> str | None:
    load_env()
    return os.environ.get("DATABASE_URL") or None


def _driver():
    try:
        import psycopg
    except ImportError:
        return None
    return psycopg


# --------------------------------------------------------------------------
# Conexión
# --------------------------------------------------------------------------

class Database:
    """
    Envoltorio mínimo sobre psycopg. Abre una conexión por operación: las
    escrituras del juego son pocas (una por partida) y así es seguro entre hilos.
    """

    def __init__(self, url: str):
        self.url = url
        self.psycopg = _driver()
        if self.psycopg is None:
            raise RuntimeError("Falta el paquete psycopg: pip install \"psycopg[binary]\"")

    @classmethod
    def from_env(cls, quiet: bool = True) -> "Database | None":
        """Devuelve la base de datos configurada y accesible, o None."""
        url = database_url()
        if not url:
            if not quiet:
                print("No hay DATABASE_URL: copia .env.example a .env y complétalo.")
            return None
        try:
            db = cls(url)
            with db.connect() as conn:
                conn.execute("SELECT 1")
            return db
        except Exception as error:
            message = f"PostgreSQL no disponible ({_short(error)}); se usan solo los archivos de games_data/"
            if quiet:
                log.warning(message)
            else:
                print(message)
            return None

    @contextmanager
    def connect(self):
        conn = self.psycopg.connect(self.url, connect_timeout=5)
        try:
            yield conn
            conn.commit()
        except Exception:
            conn.rollback()
            raise
        finally:
            conn.close()

    def init_schema(self) -> None:
        with open(SCHEMA_PATH, "r", encoding="utf-8") as handle:
            sql = handle.read()
        with self.connect() as conn:
            conn.execute(sql)

    def describe(self) -> str:
        info = self.psycopg.conninfo.conninfo_to_dict(self.url)
        return f"{info.get('user', '?')}@{info.get('host', 'localhost')}:{info.get('port', 5432)}/{info.get('dbname', '?')}"

    # ------------------------------------------------------------------
    # Jugadores
    # ------------------------------------------------------------------

    def load_profiles(self) -> dict:
        """{nombre: {"elo", "games", "log_likelihood"}} con los jugadores guardados."""
        with self.connect() as conn:
            rows = conn.execute(
                "SELECT name, estimated_elo, games, log_likelihood FROM players").fetchall()
        return {
            name: {"elo": elo, "games": games, "log_likelihood": list(ll) if ll else None}
            for name, elo, games, ll in rows
        }

    def upsert_player(self, conn, name: str, elo=None, games=None, log_likelihood=None) -> int:
        row = conn.execute(
            """
            INSERT INTO players (name, estimated_elo, games, log_likelihood)
            VALUES (%s, %s, COALESCE(%s, 0), %s)
            ON CONFLICT (name) DO UPDATE SET
                estimated_elo  = COALESCE(EXCLUDED.estimated_elo, players.estimated_elo),
                games          = CASE WHEN %s::integer IS NULL THEN players.games ELSE EXCLUDED.games END,
                log_likelihood = COALESCE(EXCLUDED.log_likelihood, players.log_likelihood),
                updated_at     = now()
            RETURNING id
            """,
            (name, elo, games, log_likelihood, games),
        ).fetchone()
        return row[0]

    def save_profile(self, name: str, profile: dict) -> None:
        with self.connect() as conn:
            self.upsert_player(conn, name, profile.get("elo"), profile.get("games"),
                               profile.get("log_likelihood"))

    # ------------------------------------------------------------------
    # Partidas del juego 3D
    # ------------------------------------------------------------------

    def record_game(self, game: dict, pgn: str, estimates: dict | None = None,
                    json_file: str | None = None, played_at=None) -> int | None:
        """
        Guarda una partida terminada con todas sus jugadas y el Elo estimado de
        cada humano. `game` es server.GameSession.snapshot(); `estimates` es
        {nombre: {"elo", "game_elo", "moves"?}}. Devuelve el id de la partida
        (None si ese archivo JSON ya estaba importado).
        """
        estimates = estimates or {}
        humans = {color: name for color, name in (game.get("humans", {}) or {}).items() if not is_ai_name(name)}
        records = game.get("records", []) or []
        with self.connect() as conn:
            if json_file:
                existing = conn.execute("SELECT id FROM games WHERE json_file = %s", (json_file,)).fetchone()
                if existing:
                    return None
            player_ids = {color: self.upsert_player(conn, name) for color, name in humans.items()}
            game_id = conn.execute(
                """
                INSERT INTO games (played_at, white, black, white_player_id, black_player_id, result,
                                   difficulty, is_pvp, consistent, total_plies, pgn, json_file)
                VALUES (COALESCE(%s, now()), %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)
                RETURNING id
                """,
                (played_at, game.get("white"), game.get("black"), player_ids.get("white"),
                 player_ids.get("black"), game.get("result") if game.get("result") in ("white", "black", "draw")
                 else None, game.get("difficulty"), bool(game.get("is_pvp", False)),
                 bool(game.get("consistent", True)), len(records), pgn, json_file),
            ).fetchone()[0]

            with conn.cursor() as cur:
                cur.executemany(
                    """
                    INSERT INTO moves (game_id, ply, color, fen, uci, last_uci, is_human)
                    VALUES (%s, %s, %s, %s, %s, %s, %s)
                    """,
                    [(game_id, ply, r.get("color"), r.get("fen"), r.get("uci"), r.get("last_uci"),
                      bool(r.get("human"))) for ply, r in enumerate(records)
                     if r.get("fen") and r.get("uci") and r.get("color") in ("white", "black")],
                )

            for color, name in humans.items():
                estimate = estimates.get(name)
                if not estimate:
                    continue
                human_moves = sum(1 for r in records if r.get("human") and r.get("color") == color)
                conn.execute(
                    """
                    INSERT INTO elo_estimates (player_id, game_id, moves, difficulty, game_elo, elo_after)
                    VALUES (%s, %s, %s, %s, %s, %s)
                    """,
                    (player_ids[color], game_id, estimate.get("moves", human_moves), game.get("difficulty"),
                     estimate.get("game_elo"), estimate.get("elo")),
                )
        return game_id

    def record_learning(self, game_id: int | None, base_id: str | None, general: dict, custom: dict) -> None:
        with self.connect() as conn:
            conn.execute(
                """
                INSERT INTO learning_updates (game_id, model_base_id, general_status, applied, steps,
                                              accuracy_before, accuracy_after, baseline_accuracy, custom_status)
                VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s)
                """,
                (game_id, base_id, general.get("status"), general.get("applied"), general.get("steps"),
                 general.get("before"), general.get("after"), general.get("baseline"),
                 json.dumps(custom, ensure_ascii=False)),
            )

    # ------------------------------------------------------------------
    # Entrenamientos
    # ------------------------------------------------------------------

    def record_run(self, kind: str, metrics: dict | None, model_id: str | None = None,
                   model_path: str | None = None, export_id: int | None = None, steps: int | None = None,
                   positions: int | None = None, params: dict | None = None) -> int:
        """Guarda un entrenamiento o evaluación con su acierto global y por cubo de Elo."""
        metrics = metrics or {}
        with self.connect() as conn:
            run_id = conn.execute(
                """
                INSERT INTO training_runs (kind, model_id, model_path, export_id, steps, positions,
                                           accuracy, val_positions, params)
                VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s)
                RETURNING id
                """,
                (kind, model_id, model_path, export_id, steps, positions, metrics.get("accuracy"),
                 metrics.get("n"), json.dumps(params or {}, ensure_ascii=False)),
            ).fetchone()[0]
            per_bucket = metrics.get("per_bucket") or []
            with conn.cursor() as cur:
                cur.executemany(
                    "INSERT INTO run_accuracy (run_id, elo_bucket, accuracy) VALUES (%s, %s, %s)",
                    [(run_id, bucket, float(acc)) for bucket, acc in enumerate(per_bucket) if acc is not None],
                )
        return run_id


def is_ai_name(name) -> bool:
    """Nombres que usa el juego para la IA: "IA", "IA (Medio)", "IA · Medio"…"""
    text = (name or "").strip()
    return text == "IA" or text.startswith(("IA (", "IA ·"))


def _short(error: Exception) -> str:
    text = str(error).strip().splitlines()
    return text[-1] if text else error.__class__.__name__


def safe_call(db: Database | None, what: str, fn, *args, **kwargs):
    """Ejecuta una escritura en la base de datos sin que un fallo afecte al juego."""
    if db is None:
        return None
    try:
        return fn(*args, **kwargs)
    except Exception as error:
        log.warning("No se pudo %s en PostgreSQL: %s", what, _short(error))
        return None


# --------------------------------------------------------------------------
# Instalación
# --------------------------------------------------------------------------

def setup(admin_url: str | None = None, with_test_db: bool = True) -> Database:
    """
    Crea (si faltan) el usuario y la base de datos de DATABASE_URL usando una
    conexión de administrador, y aplica el esquema. Con with_test_db crea además
    <base>_test para las pruebas automáticas.
    """
    psycopg = _driver()
    if psycopg is None:
        raise RuntimeError("Falta el paquete psycopg: pip install \"psycopg[binary]\"")
    url = database_url()
    if not url:
        raise RuntimeError("Falta DATABASE_URL. Copia .env.example a .env y complétalo.")
    admin_url = admin_url or os.environ.get("POSTGRES_ADMIN_URL")

    target = psycopg.conninfo.conninfo_to_dict(url)
    user, password, dbname = target.get("user"), target.get("password"), target.get("dbname")
    if not (user and dbname):
        raise RuntimeError("DATABASE_URL debe indicar usuario y base de datos")

    if admin_url:
        from psycopg import sql

        admin = psycopg.connect(admin_url, autocommit=True, connect_timeout=5)
        try:
            if not admin.execute("SELECT 1 FROM pg_roles WHERE rolname = %s", (user,)).fetchone():
                admin.execute(sql.SQL("CREATE ROLE {} LOGIN PASSWORD {}").format(
                    sql.Identifier(user), sql.Literal(password or "")))
                print(f"Usuario creado: {user}")
            names = [dbname] + ([f"{dbname}_test"] if with_test_db else [])
            for name in names:
                if not admin.execute("SELECT 1 FROM pg_database WHERE datname = %s", (name,)).fetchone():
                    admin.execute(sql.SQL("CREATE DATABASE {} OWNER {} ENCODING 'UTF8' TEMPLATE template0").format(
                        sql.Identifier(name), sql.Identifier(user)))
                    print(f"Base de datos creada: {name}")
        finally:
            admin.close()
    else:
        print("Sin POSTGRES_ADMIN_URL: se supone que el usuario y la base ya existen.")

    db = Database(url)
    db.init_schema()
    print(f"Esquema aplicado en {db.describe()}")
    if with_test_db and admin_url:
        test_db = Database(test_url(url))
        test_db.init_schema()
        print(f"Esquema aplicado en {test_db.describe()}")
    return db


def test_url(url: str | None = None) -> str | None:
    """URL de la base de pruebas: TEST_DATABASE_URL o DATABASE_URL con '_test' en el nombre."""
    load_env()
    if os.environ.get("TEST_DATABASE_URL"):
        return os.environ["TEST_DATABASE_URL"]
    url = url or database_url()
    psycopg = _driver()
    if not url or psycopg is None:
        return None
    params = psycopg.conninfo.conninfo_to_dict(url)
    params["dbname"] = f"{params.get('dbname', 'ajedrez_ia')}_test"
    return psycopg.conninfo.make_conninfo(**params)


# --------------------------------------------------------------------------
# Migración de los archivos existentes
# --------------------------------------------------------------------------

def migrate_files(db: Database, games_dir: str = "games_data") -> dict:
    """Importa a la base de datos los perfiles y partidas JSON guardados antes de tenerla."""
    from datetime import datetime

    summary = {"players": 0, "games": 0, "skipped": 0, "estimates": 0}
    profiles_path = os.path.join(games_dir, "player_profiles.json")
    if os.path.exists(profiles_path):
        with open(profiles_path, "r", encoding="utf-8") as handle:
            profiles = json.load(handle)
        for name, profile in profiles.items():
            db.save_profile(name, profile)
            summary["players"] += 1

    if os.path.isdir(games_dir):
        for filename in sorted(os.listdir(games_dir)):
            if not (filename.startswith("game_") and filename.endswith(".json")):
                continue
            path = os.path.join(games_dir, filename)
            try:
                with open(path, "r", encoding="utf-8") as handle:
                    data = json.load(handle)
            except (OSError, ValueError) as error:
                print(f"  {filename}: no se pudo leer ({error})")
                continue
            meta = data.get("metadata", {})
            game = {
                "white": meta.get("player_white"), "black": meta.get("player_black"),
                "result": meta.get("result"), "difficulty": meta.get("difficulty"),
                "is_pvp": meta.get("is_pvp", False), "humans": meta.get("humans", {}),
                "records": data.get("moves", []), "consistent": True,
            }
            played_at = None
            if meta.get("date"):
                try:
                    played_at = datetime.fromisoformat(meta["date"]).astimezone()
                except ValueError:
                    played_at = None
            estimates = meta.get("estimated_elo") or {}
            game_id = db.record_game(game, data.get("pgn"), estimates, json_file=filename, played_at=played_at)
            if game_id is None:
                summary["skipped"] += 1
            else:
                summary["games"] += 1
                summary["estimates"] += len(estimates)
    return summary
