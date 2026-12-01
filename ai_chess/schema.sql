-- Esquema PostgreSQL de Ajedrez IA (idempotente: se puede ejecutar varias veces).
-- Lo aplica: python main_ai.py db setup

CREATE TABLE IF NOT EXISTS schema_version (
    version     integer PRIMARY KEY,
    applied_at  timestamptz NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------------
-- Partidas jugadas en el juego 3D
-- ---------------------------------------------------------------------------

-- Jugadores humanos y su nivel estimado (antes: games_data/player_profiles.json)
CREATE TABLE IF NOT EXISTS players (
    id              serial PRIMARY KEY,
    name            text NOT NULL UNIQUE,
    estimated_elo   integer,
    games           integer NOT NULL DEFAULT 0,
    log_likelihood  double precision[],          -- evidencia acumulada por cubo de Elo
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS games (
    id               bigserial PRIMARY KEY,
    played_at        timestamptz NOT NULL DEFAULT now(),
    white            text,
    black            text,
    white_player_id  integer REFERENCES players(id) ON DELETE SET NULL,
    black_player_id  integer REFERENCES players(id) ON DELETE SET NULL,
    result           text CHECK (result IN ('white', 'black', 'draw')),   -- NULL: sin terminar
    difficulty       text,
    is_pvp           boolean NOT NULL DEFAULT false,
    consistent       boolean NOT NULL DEFAULT true,  -- false si faltaron jugadas en el registro
    total_plies      integer NOT NULL DEFAULT 0,
    pgn              text,
    json_file        text UNIQUE                     -- respaldo en games_data/
);
CREATE INDEX IF NOT EXISTS games_played_at_idx ON games (played_at);

CREATE TABLE IF NOT EXISTS moves (
    game_id   bigint NOT NULL REFERENCES games(id) ON DELETE CASCADE,
    ply       integer NOT NULL,
    color     text NOT NULL CHECK (color IN ('white', 'black')),
    fen       text NOT NULL,                     -- posición antes de la jugada
    uci       text NOT NULL,
    last_uci  text,
    is_human  boolean NOT NULL,
    PRIMARY KEY (game_id, ply)
);
CREATE INDEX IF NOT EXISTS moves_human_idx ON moves (game_id) WHERE is_human;

-- Nivel estimado en cada partida (evolución del jugador)
CREATE TABLE IF NOT EXISTS elo_estimates (
    id          bigserial PRIMARY KEY,
    player_id   integer NOT NULL REFERENCES players(id) ON DELETE CASCADE,
    game_id     bigint REFERENCES games(id) ON DELETE SET NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    moves       integer,
    difficulty  text,
    game_elo    integer,                          -- nivel visto solo en esta partida
    elo_after   integer                           -- nivel acumulado tras la partida
);
CREATE INDEX IF NOT EXISTS elo_estimates_player_idx ON elo_estimates (player_id, created_at);

-- Resultado del aprendizaje tras cada partida
CREATE TABLE IF NOT EXISTS learning_updates (
    id                 bigserial PRIMARY KEY,
    game_id            bigint REFERENCES games(id) ON DELETE CASCADE,
    created_at         timestamptz NOT NULL DEFAULT now(),
    model_base_id      text,
    general_status     text,
    applied            boolean,
    steps              integer,
    accuracy_before    real,
    accuracy_after     real,
    baseline_accuracy  real,
    custom_status      jsonb
);

-- ---------------------------------------------------------------------------
-- Catálogo de partidas de Lichess
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS lichess_sources (
    id               serial PRIMARY KEY,
    source           text NOT NULL UNIQUE,        -- URL o ruta del .pgn(.zst)
    first_import_at  timestamptz NOT NULL DEFAULT now(),
    last_import_at   timestamptz NOT NULL DEFAULT now(),
    games_scanned    bigint NOT NULL DEFAULT 0,   -- de la última importación
    games_cataloged  bigint NOT NULL DEFAULT 0    -- acumulado
);

CREATE TABLE IF NOT EXISTS lichess_games (
    id                 bigserial PRIMARY KEY,
    lichess_id         text NOT NULL UNIQUE,
    source_id          integer REFERENCES lichess_sources(id) ON DELETE SET NULL,
    played_on          date,
    speed              text,                       -- blitz / rapid / classical
    base_seconds       integer,
    increment_seconds  integer,
    white_elo          smallint NOT NULL,
    black_elo          smallint NOT NULL,
    white_bucket       smallint NOT NULL,
    black_bucket       smallint NOT NULL,
    result             smallint NOT NULL CHECK (result IN (-1, 0, 1)),   -- para las blancas
    termination        text,
    eco                text,
    opening            text,
    plies              smallint NOT NULL,
    moves_uci          text NOT NULL,              -- jugadas UCI separadas por espacios
    clocks             smallint[],                 -- segundos en el reloj tras cada jugada (-1: sin dato)
    split              char(1) NOT NULL CHECK (split IN ('t', 'v'))     -- entrenamiento / validación fija
);
CREATE INDEX IF NOT EXISTS lichess_games_white_bucket_idx ON lichess_games (white_bucket);
CREATE INDEX IF NOT EXISTS lichess_games_black_bucket_idx ON lichess_games (black_bucket);
CREATE INDEX IF NOT EXISTS lichess_games_played_on_idx ON lichess_games (played_on);
CREATE INDEX IF NOT EXISTS lichess_games_source_idx ON lichess_games (source_id);

-- ---------------------------------------------------------------------------
-- Conjuntos exportados y entrenamientos
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS dataset_exports (
    id               serial PRIMARY KEY,
    created_at       timestamptz NOT NULL DEFAULT now(),
    out_dir          text NOT NULL,
    filters          jsonb NOT NULL,
    lichess_games    integer NOT NULL DEFAULT 0,
    local_positions  integer NOT NULL DEFAULT 0,
    train_positions  bigint NOT NULL DEFAULT 0,
    val_positions    bigint NOT NULL DEFAULT 0,
    per_bucket       bigint[],
    finished         boolean NOT NULL DEFAULT false
);

CREATE TABLE IF NOT EXISTS dataset_export_games (
    export_id        integer NOT NULL REFERENCES dataset_exports(id) ON DELETE CASCADE,
    lichess_game_id  bigint NOT NULL REFERENCES lichess_games(id) ON DELETE CASCADE,
    PRIMARY KEY (export_id, lichess_game_id)
);
CREATE INDEX IF NOT EXISTS dataset_export_games_game_idx ON dataset_export_games (lichess_game_id);

CREATE TABLE IF NOT EXISTS training_runs (
    id              serial PRIMARY KEY,
    created_at      timestamptz NOT NULL DEFAULT now(),
    kind            text NOT NULL CHECK (kind IN ('train', 'evaluate', 'import')),
    model_id        text,
    model_path      text,
    export_id       integer REFERENCES dataset_exports(id) ON DELETE SET NULL,
    steps           bigint,
    positions       bigint,
    accuracy        real,
    val_positions   integer,
    params          jsonb
);

CREATE TABLE IF NOT EXISTS run_accuracy (
    run_id      integer NOT NULL REFERENCES training_runs(id) ON DELETE CASCADE,
    elo_bucket  smallint NOT NULL,
    accuracy    real NOT NULL,
    PRIMARY KEY (run_id, elo_bucket)
);

INSERT INTO schema_version (version) VALUES (1) ON CONFLICT DO NOTHING;
