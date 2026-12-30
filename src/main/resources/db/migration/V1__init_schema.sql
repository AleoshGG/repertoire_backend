-- ============================================================================
-- V1__init_schema.sql
-- Initial PostgreSQL 17 schema for repertoire-backend (3NF)
-- ============================================================================

-- ============================================================================
-- ENUMS
-- ============================================================================

CREATE TYPE user_role AS ENUM (
    'admin_group',
    'member_group'
);

CREATE TYPE device_platform AS ENUM (
    'android',
    'ios',
    'web'
);

CREATE TYPE liturgical_season AS ENUM (
    'ordinario',
    'adviento',
    'navidad',
    'cuaresma',
    'pascua',
    'triduo_pascual',
    'solemnidad'
);

CREATE TYPE liturgical_moment AS ENUM (
    'entrada',
    'acto_penitencial',
    'gloria',
    'aleluya',
    'ofertorio',
    'santo',
    'padre_nuestro',
    'cordero',
    'paz',
    'comunion',
    'salida'
);

CREATE TYPE song_use AS ENUM (
    'adoracion',
    'meditacion',
    'rosario',
    'animacion',
    'procesiones',
    'diferentes_usos',
    'difunto'
);

-- ============================================================================
-- TRIGGER FUNCTIONS
-- ============================================================================

CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$;

-- ============================================================================
-- 1. IDENTIDAD, GRUPOS, SESIONES Y PUSH
-- ============================================================================

CREATE TABLE groups (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    name        TEXT        NOT NULL CHECK (length(btrim(name)) > 0),
    invite_code TEXT        NOT NULL CHECK (length(btrim(invite_code)) > 0),
    avatar_url  TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_groups_invite_code
    ON groups (invite_code)
    WHERE deleted_at IS NULL;

CREATE TRIGGER trg_groups_updated_at
    BEFORE UPDATE ON groups
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

CREATE TABLE users (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    nickname    TEXT        NOT NULL CHECK (length(btrim(nickname)) > 0),
    user_tag    TEXT        NOT NULL UNIQUE CHECK (length(btrim(user_tag)) > 0),
    avatar_url  TEXT,
    group_id    UUID        REFERENCES groups (id) ON DELETE SET NULL,
    role        user_role,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ,
    CONSTRAINT chk_users_group_role CHECK (
        (group_id IS NULL AND role IS NULL)
        OR (group_id IS NOT NULL AND role IS NOT NULL)
    )
);

CREATE INDEX idx_users_group_id
    ON users (group_id);

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

-- Keep chk_users_group_role consistent when a group is hard-deleted (ON DELETE SET NULL on group_id)
CREATE OR REPLACE FUNCTION clear_user_role_on_group_delete()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    UPDATE users
    SET group_id = NULL,
        role     = NULL
    WHERE group_id = OLD.id;
    RETURN OLD;
END;
$$;

CREATE TRIGGER trg_groups_clear_user_role
    BEFORE DELETE ON groups
    FOR EACH ROW
    EXECUTE FUNCTION clear_user_role_on_group_delete();

CREATE TABLE fcm_tokens (
    id           UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID            NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token        TEXT            NOT NULL CHECK (length(btrim(token)) > 0),
    device_id    TEXT,
    platform     device_platform NOT NULL,
    is_active    BOOLEAN         NOT NULL DEFAULT TRUE,
    last_used_at TIMESTAMPTZ     NOT NULL DEFAULT now(),
    created_at   TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ     NOT NULL DEFAULT now(),
    deleted_at   TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_fcm_tokens_token_active
    ON fcm_tokens (token)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_fcm_tokens_user_id
    ON fcm_tokens (user_id);

CREATE INDEX idx_fcm_tokens_active_user
    ON fcm_tokens (user_id)
    WHERE is_active = TRUE AND deleted_at IS NULL;

CREATE TRIGGER trg_fcm_tokens_updated_at
    BEFORE UPDATE ON fcm_tokens
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

CREATE TABLE refresh_tokens (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash TEXT        NOT NULL UNIQUE CHECK (length(btrim(token_hash)) > 0),
    family_id  UUID        NOT NULL,
    device_id  TEXT,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT chk_refresh_tokens_expiry CHECK (expires_at > created_at)
);

CREATE INDEX idx_refresh_tokens_user_id
    ON refresh_tokens (user_id);

CREATE INDEX idx_refresh_tokens_family_id
    ON refresh_tokens (family_id);

CREATE INDEX idx_refresh_tokens_active_expires
    ON refresh_tokens (expires_at)
    WHERE revoked_at IS NULL AND deleted_at IS NULL;

CREATE TRIGGER trg_refresh_tokens_updated_at
    BEFORE UPDATE ON refresh_tokens
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

-- ============================================================================
-- 2. REPERTORIO DE CANTOS
-- ============================================================================

CREATE TABLE songs (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id            UUID        NOT NULL REFERENCES groups (id) ON DELETE CASCADE,
    title               TEXT        NOT NULL CHECK (length(btrim(title)) > 0),
    musical_key         TEXT        NOT NULL CHECK (length(btrim(musical_key)) > 0),
    is_liturgical       BOOLEAN     NOT NULL DEFAULT TRUE,
    default_bpm         INTEGER     CHECK (default_bpm IS NULL OR default_bpm BETWEEN 30 AND 300),
    reference_audio_url TEXT,
    lyrics              JSONB       NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(lyrics) = 'array'),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at          TIMESTAMPTZ
);

CREATE INDEX idx_songs_group_id
    ON songs (group_id);

CREATE INDEX idx_songs_group_recent
    ON songs (group_id, updated_at DESC)
    WHERE deleted_at IS NULL;

CREATE TRIGGER trg_songs_updated_at
    BEFORE UPDATE ON songs
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

CREATE TABLE song_liturgical_seasons (
    song_id    UUID              NOT NULL REFERENCES songs (id) ON DELETE CASCADE,
    season     liturgical_season NOT NULL,
    created_at TIMESTAMPTZ       NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ       NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    PRIMARY KEY (song_id, season)
);

CREATE INDEX idx_song_seasons_season
    ON song_liturgical_seasons (season)
    WHERE deleted_at IS NULL;

CREATE TRIGGER trg_song_liturgical_seasons_updated_at
    BEFORE UPDATE ON song_liturgical_seasons
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

CREATE TABLE song_liturgical_moments (
    song_id    UUID              NOT NULL REFERENCES songs (id) ON DELETE CASCADE,
    moment     liturgical_moment NOT NULL,
    created_at TIMESTAMPTZ       NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ       NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    PRIMARY KEY (song_id, moment)
);

CREATE INDEX idx_song_moments_moment
    ON song_liturgical_moments (moment)
    WHERE deleted_at IS NULL;

CREATE TRIGGER trg_song_liturgical_moments_updated_at
    BEFORE UPDATE ON song_liturgical_moments
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

CREATE TABLE song_uses (
    song_id    UUID        NOT NULL REFERENCES songs (id) ON DELETE CASCADE,
    use_type   song_use    NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    PRIMARY KEY (song_id, use_type)
);

CREATE INDEX idx_song_uses_type
    ON song_uses (use_type)
    WHERE deleted_at IS NULL;

CREATE TRIGGER trg_song_uses_updated_at
    BEFORE UPDATE ON song_uses
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

-- ============================================================================
-- 3. ESQUEMAS PUBLICADOS
-- ============================================================================

CREATE TABLE schemas (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id     UUID        NOT NULL REFERENCES groups (id) ON DELETE CASCADE,
    name         TEXT        NOT NULL CHECK (length(btrim(name)) > 0),
    is_weekly    BOOLEAN     NOT NULL DEFAULT FALSE,
    is_rehearsal BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at   TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_schemas_weekly_per_group
    ON schemas (group_id)
    WHERE is_weekly = TRUE AND deleted_at IS NULL;

CREATE INDEX idx_schemas_group_id
    ON schemas (group_id);

CREATE INDEX idx_schemas_group_recent
    ON schemas (group_id, updated_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_schemas_group_rehearsal
    ON schemas (group_id)
    WHERE is_rehearsal = TRUE AND deleted_at IS NULL;

CREATE TRIGGER trg_schemas_updated_at
    BEFORE UPDATE ON schemas
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

CREATE TABLE schema_songs (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    schema_id  UUID        NOT NULL REFERENCES schemas (id) ON DELETE CASCADE,
    song_id    UUID        NOT NULL REFERENCES songs (id) ON DELETE RESTRICT,
    position   INTEGER     NOT NULL CHECK (position >= 1),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_schema_songs_order
    ON schema_songs (schema_id, position)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_schema_songs_schema_id
    ON schema_songs (schema_id);

CREATE INDEX idx_schema_songs_song_id
    ON schema_songs (song_id);

CREATE TRIGGER trg_schema_songs_updated_at
    BEFORE UPDATE ON schema_songs
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_at();

-- Enforce same-group ownership between schema and song without duplicating group_id (preserves 3NF)
CREATE OR REPLACE FUNCTION check_schema_song_same_group()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_schema_group_id UUID;
    v_song_group_id   UUID;
BEGIN
    SELECT group_id INTO v_schema_group_id FROM schemas WHERE id = NEW.schema_id;
    SELECT group_id INTO v_song_group_id   FROM songs   WHERE id = NEW.song_id;

    IF v_schema_group_id IS DISTINCT FROM v_song_group_id THEN
        RAISE EXCEPTION 'schema_songs integrity violation: song % does not belong to the same group as schema %',
            NEW.song_id, NEW.schema_id
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_schema_songs_same_group
    BEFORE INSERT OR UPDATE OF schema_id, song_id ON schema_songs
    FOR EACH ROW
    EXECUTE FUNCTION check_schema_song_same_group();
