import os
from pathlib import Path

from dotenv import load_dotenv
from sqlalchemy import BigInteger, Column, ForeignKey, Integer, LargeBinary, MetaData, Table, Text
from sqlalchemy import create_engine, event, text
from sqlalchemy.engine import URL, make_url
from sqlalchemy.exc import ArgumentError


BACKEND_DIR = Path(__file__).resolve().parent
load_dotenv(BACKEND_DIR.parent / ".env.local")
load_dotenv(BACKEND_DIR.parent / ".env")
DATABASE = Path(os.environ.get("PF_COACH_DB", BACKEND_DIR / "coaching.sqlite3"))

metadata = MetaData()
Table(
    "users", metadata,
    Column("id", Integer, primary_key=True),
    Column("email", Text, nullable=False, unique=True),
    Column("password_salt", LargeBinary, nullable=False),
    Column("password_hash", LargeBinary, nullable=False),
)
Table(
    "training_plans", metadata,
    Column("user_id", Integer, ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
    Column("plan_json", Text, nullable=False),
)
Table(
    "sessions", metadata,
    Column("token_hash", LargeBinary, primary_key=True),
    Column("user_id", Integer, ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
    Column("expires_at", BigInteger, nullable=False),
)
Table(
    "training_plan_copies", metadata,
    Column("user_id", Integer, ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
    Column("plan_json", Text, nullable=False),
    Column("revision", Integer, nullable=False),
)



def postgres_url(value: str) -> URL:
    try:
        url = make_url(value)
    except ArgumentError:
        raise RuntimeError("Die PostgreSQL-Verbindungsadresse ist ungültig.") from None
    if url.get_backend_name() not in ("postgres", "postgresql") or not url.host:
        raise RuntimeError("Die Datenbankadresse muss auf PostgreSQL verweisen.")
    return url.set(drivername="postgresql+psycopg")


database_url = os.environ.get("DATABASE_URL")
if database_url:
    url = postgres_url(database_url)
    direct_setting = os.environ.get("DATABASE_URL_UNPOOLED")
    schema_url = postgres_url(direct_setting) if direct_setting else url
    if not direct_setting and url.host.endswith(".neon.tech") and "-pooler." in url.host:
        schema_url = url.set(host=url.host.replace("-pooler.", ".", 1))
    engine = create_engine(url, pool_pre_ping=True, hide_parameters=True, connect_args={"connect_timeout": 15})
    schema_engine = engine if schema_url == url else create_engine(
        schema_url, hide_parameters=True, connect_args={"connect_timeout": 15},
    )
else:
    engine = create_engine(URL.create("sqlite", database=str(DATABASE)), hide_parameters=True)
    schema_engine = engine

    @event.listens_for(engine, "connect")
    def enable_sqlite_foreign_keys(connection, _):
        connection.execute("PRAGMA foreign_keys = ON")


def initialize_schema() -> None:
    if engine.dialect.name == "sqlite":
        DATABASE.parent.mkdir(parents=True, exist_ok=True)
    with schema_engine.begin() as connection:
        if connection.dialect.name == "postgresql":
            connection.execute(text("SELECT pg_advisory_xact_lock(hashtext('python-fitness-coaching:schema'))"))
        metadata.create_all(connection)


def database():
    return engine.begin()
