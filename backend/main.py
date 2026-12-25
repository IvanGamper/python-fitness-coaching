import hashlib
import hmac
import os
import secrets
import sqlite3
import time
from contextlib import asynccontextmanager, contextmanager
from pathlib import Path
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, HTTPException, Response
from fastapi.responses import FileResponse
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel, Field, ValidationError


BACKEND_DIR = Path(__file__).resolve().parent
DATABASE = Path(os.environ.get("PF_COACH_DB", BACKEND_DIR / "coaching.sqlite3"))
DEMO_VIDEO = Path(os.environ.get("PF_COACH_VIDEO", BACKEND_DIR / "media" / "demo-exercise.mp4"))
DEMO_EMAIL = "demo@pythonfitness.test"
DEMO_PASSWORD = "TrainingDemo2026!"
SESSION_TTL_SECONDS = 8 * 60 * 60
PASSWORD_ITERATIONS = 600_000
VIDEO_ROUTE = "/api/v1/exercises/"


class LoginRequest(BaseModel):
    email: str = Field(min_length=1, max_length=254)
    password: str = Field(min_length=1, max_length=256)


class LoginResponse(BaseModel):
    access_token: str
    token_type: Literal["bearer"] = "bearer"


class Exercise(BaseModel):
    name: str
    sets: int
    reps: str
    instructions: str
    video_path: str | None = None


class Day(BaseModel):
    name: str
    exercises: list[Exercise]


class TrainingPlan(BaseModel):
    name: str
    days: list[Day]


DEMO_PLAN = TrainingPlan(
    name="Kraft & Mobility",
    days=[
        Day(
            name="Einheit 1",
            exercises=[
                Exercise(
                    name="Schultertraining",
                    sets=3,
                    reps="8–12",
                    instructions=(
                        "Der Clip zeigt einen Einblick in Ivans Schultertraining. "
                        "Sätze und Wiederholungen sind Beispieldaten."
                    ),
                    video_path=f"{VIDEO_ROUTE}demo-exercise/video",
                ),
            ],
        ),
    ],
)


OWNER_PLAN = TrainingPlan(
    name="Kraft & Mobility",
    days=[
        Day(
            name="Einheit 1 · Mobility",
            exercises=[
                Exercise(
                    name="Brustwirbelsäulen-Rotation",
                    sets=2,
                    reps="8 je Seite",
                    instructions="Öffne den Oberkörper im Vierfüßlerstand langsam zur Seite.",
                ),
                Exercise(
                    name="Schulterflexion an der Wand",
                    sets=2,
                    reps="8",
                    instructions="Führe die Arme kontrolliert an der Wand nach oben.",
                ),
            ],
        ),
        Day(
            name="Einheit 2 · Handstand",
            exercises=[
                Exercise(
                    name="Handgelenke im Vierfüßlerstand",
                    sets=2,
                    reps="10",
                    instructions="Verlagere dein Gewicht langsam vor und zurück.",
                ),
                Exercise(
                    name="Handstand an der Wand",
                    sets=3,
                    reps="15–25 Sek.",
                    instructions="Setz die Hände stabil auf und schieb die Schultern nach oben.",
                ),
            ],
        ),
        Day(
            name="Einheit 3 · Zugtraining",
            exercises=[
                Exercise(
                    name="Latzug am Kabel",
                    sets=3,
                    reps="8–12",
                    instructions="Zieh die Ellenbogen kontrolliert Richtung Rumpf.",
                ),
                Exercise(
                    name="Aufrechtes Kabelrudern",
                    sets=3,
                    reps="10–12",
                    instructions="Führe das Kabel kontrolliert vor dem Körper hoch.",
                ),
                Exercise(
                    name="Bizepscurls",
                    sets=2,
                    reps="10–15",
                    instructions="Halte den Oberkörper ruhig und senk das Gewicht langsam ab.",
                ),
            ],
        ),
    ],
)


@contextmanager
def database():
    connection = sqlite3.connect(DATABASE)
    connection.row_factory = sqlite3.Row
    connection.execute("PRAGMA foreign_keys = ON")
    try:
        with connection:
            yield connection
    finally:
        connection.close()


def password_hash(password: str, salt: bytes) -> bytes:
    return hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, PASSWORD_ITERATIONS)


def token_hash(token: str) -> bytes:
    return hashlib.sha256(token.encode("utf-8")).digest()


def create_account_if_missing(
    connection: sqlite3.Connection, email: str, password: str, plan: TrainingPlan,
) -> None:
    user = connection.execute("SELECT id FROM users WHERE email = ?", (email,)).fetchone()
    if user is None:
        salt = secrets.token_bytes(16)
        connection.execute(
            """
            INSERT INTO users (email, password_salt, password_hash) VALUES (?, ?, ?)
            ON CONFLICT(email) DO NOTHING
            """,
            (email, salt, password_hash(password, salt)),
        )
    connection.execute(
        """
        INSERT INTO training_plans (user_id, plan_json)
        SELECT id, ? FROM users WHERE email = ?
        ON CONFLICT(user_id) DO NOTHING
        """,
        (plan.model_dump_json(), email),
    )


def initialize_database() -> None:
    owner_email = os.environ.get("PF_COACH_OWNER_EMAIL", "").strip().lower()
    owner_password = os.environ.get("PF_COACH_OWNER_PASSWORD", "")
    owner = None
    if owner_email or owner_password:
        if not owner_email or not owner_password.strip() or owner_email == DEMO_EMAIL:
            raise RuntimeError("Das eigene Konto braucht eine separate E-Mail-Adresse und ein Passwort.")
        try:
            owner = LoginRequest(email=owner_email, password=owner_password)
        except ValidationError:
            raise RuntimeError("Die Zugangsdaten des eigenen Kontos sind zu lang.") from None

    DATABASE.parent.mkdir(parents=True, exist_ok=True)
    with database() as connection:
        connection.executescript(
            """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY,
                email TEXT NOT NULL UNIQUE,
                password_salt BLOB NOT NULL,
                password_hash BLOB NOT NULL
            );
            CREATE TABLE IF NOT EXISTS training_plans (
                user_id INTEGER PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
                plan_json TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS sessions (
                token_hash BLOB PRIMARY KEY NOT NULL,
                user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                expires_at INTEGER NOT NULL
            );
            """
        )
        create_account_if_missing(connection, DEMO_EMAIL, DEMO_PASSWORD, DEMO_PLAN)
        if owner is not None:
            create_account_if_missing(connection, owner.email, owner.password, OWNER_PLAN)


@asynccontextmanager
async def lifespan(_: FastAPI):
    initialize_database()
    yield


app = FastAPI(title="Python Fitness Coaching", version="0.1.0", lifespan=lifespan)
bearer = HTTPBearer(auto_error=False)


def unauthorized(message: str) -> HTTPException:
    return HTTPException(401, message, headers={"WWW-Authenticate": "Bearer"})


def signed_in_user(
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)],
) -> int:
    if credentials is None:
        raise unauthorized("Bitte melde dich an.")

    with database() as connection:
        session = connection.execute(
            "SELECT user_id FROM sessions WHERE token_hash = ? AND expires_at > ?",
            (token_hash(credentials.credentials), int(time.time())),
        ).fetchone()
    if session is None:
        raise unauthorized("Deine Sitzung ist ungültig oder abgelaufen.")
    return session["user_id"]


def read_plan(user_id: int) -> TrainingPlan:
    with database() as connection:
        row = connection.execute(
            "SELECT plan_json FROM training_plans WHERE user_id = ?", (user_id,),
        ).fetchone()
    if row is None:
        raise HTTPException(404, "Dir wurde noch kein Trainingsplan zugewiesen.")
    return TrainingPlan.model_validate_json(row["plan_json"])


@app.post("/api/v1/auth/login")
def login(request: LoginRequest, response: Response) -> LoginResponse:
    email = request.email.strip().lower()
    with database() as connection:
        user = connection.execute(
            "SELECT id, password_salt, password_hash FROM users WHERE email = ?", (email,),
        ).fetchone()
        if user is None or not hmac.compare_digest(
            password_hash(request.password, user["password_salt"]), user["password_hash"],
        ):
            raise unauthorized("E-Mail-Adresse oder Passwort ist falsch.")

        token = secrets.token_urlsafe(32)
        now = int(time.time())
        connection.execute("DELETE FROM sessions WHERE expires_at <= ?", (now,))
        connection.execute(
            "INSERT INTO sessions (token_hash, user_id, expires_at) VALUES (?, ?, ?)",
            (token_hash(token), user["id"], now + SESSION_TTL_SECONDS),
        )
    response.headers["Cache-Control"] = "no-store"
    return LoginResponse(access_token=token)


@app.get("/api/v1/training-plan")
def training_plan(user_id: Annotated[int, Depends(signed_in_user)], response: Response) -> TrainingPlan:
    response.headers["Cache-Control"] = "no-store"
    return read_plan(user_id)


@app.get("/api/v1/exercises/{exercise_id}/video")
@app.head("/api/v1/exercises/{exercise_id}/video", include_in_schema=False)
def exercise_video(exercise_id: str, user_id: Annotated[int, Depends(signed_in_user)]) -> FileResponse:
    if exercise_id != "demo-exercise":
        raise HTTPException(404, "Das Video ist nicht verfügbar.")
    plan = read_plan(user_id)
    own_video_path = f"{VIDEO_ROUTE}{exercise_id}/video"
    for day in plan.days:
        if any(exercise.video_path == own_video_path for exercise in day.exercises):
            if DEMO_VIDEO.is_file():
                return FileResponse(DEMO_VIDEO, media_type="video/mp4", headers={"Cache-Control": "private, no-store"})
            break
    raise HTTPException(404, "Das Video ist nicht verfügbar.")
