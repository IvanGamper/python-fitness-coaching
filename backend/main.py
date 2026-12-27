import hashlib
import hmac
import os
import secrets
import time
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, HTTPException, Response
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel, Field, ValidationError
from sqlalchemy import Connection, text

from storage import BACKEND_DIR, database, initialize_schema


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


def password_hash(password: str, salt: bytes) -> bytes:
    return hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, PASSWORD_ITERATIONS)


def token_hash(token: str) -> bytes:
    return hashlib.sha256(token.encode("utf-8")).digest()


def insert_account(connection: Connection, email: str, password: str) -> bool:
    salt = secrets.token_bytes(16)
    result = connection.execute(
        text("""
        INSERT INTO users (email, password_salt, password_hash)
        VALUES (:email, :salt, :password_hash)
        ON CONFLICT(email) DO NOTHING
        """),
        {"email": email, "salt": salt, "password_hash": password_hash(password, salt)},
    )
    return result.rowcount == 1


def assign_initial_plan(connection: Connection, email: str, plan: TrainingPlan) -> None:
    connection.execute(
        text("""
        INSERT INTO training_plans (user_id, plan_json)
        SELECT id, :plan FROM users WHERE email = :email
        ON CONFLICT(user_id) DO NOTHING
        """),
        {"plan": plan.model_dump_json(), "email": email},
    )


def create_account_if_missing(
    connection: Connection, email: str, password: str, plan: TrainingPlan,
) -> None:
    user = connection.execute(text("SELECT id FROM users WHERE email = :email"), {"email": email}).first()
    if user is None:
        insert_account(connection, email, password)
    assign_initial_plan(connection, email, plan)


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

    initialize_schema()
    with database() as connection:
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
            text("SELECT user_id FROM sessions WHERE token_hash = :token AND expires_at > :now"),
            {"token": token_hash(credentials.credentials), "now": int(time.time())},
        ).mappings().first()
    if session is None:
        raise unauthorized("Deine Sitzung ist ungültig oder abgelaufen.")
    return session["user_id"]


def read_plan(user_id: int) -> TrainingPlan:
    with database() as connection:
        row = connection.execute(
            text("SELECT plan_json FROM training_plans WHERE user_id = :user_id"),
            {"user_id": user_id},
        ).mappings().first()
    if row is None:
        raise HTTPException(404, "Dir wurde noch kein Trainingsplan zugewiesen.")
    return TrainingPlan.model_validate_json(row["plan_json"])


@app.post("/api/v1/auth/login")
def login(request: LoginRequest, response: Response) -> LoginResponse:
    email = request.email.strip().lower()
    with database() as connection:
        user = connection.execute(
            text("SELECT id, password_salt, password_hash FROM users WHERE email = :email"),
            {"email": email},
        ).mappings().first()
        if user is None or not hmac.compare_digest(
            password_hash(request.password, user["password_salt"]), user["password_hash"],
        ):
            raise unauthorized("E-Mail-Adresse oder Passwort ist falsch.")

        token = secrets.token_urlsafe(32)
        now = int(time.time())
        connection.execute(text("DELETE FROM sessions WHERE expires_at <= :now"), {"now": now})
        connection.execute(
            text("INSERT INTO sessions (token_hash, user_id, expires_at) VALUES (:token, :user, :expires)"),
            {"token": token_hash(token), "user": user["id"], "expires": now + SESSION_TTL_SECONDS},
        )
    response.headers["Cache-Control"] = "no-store"
    return LoginResponse(access_token=token)


@app.get("/api/v1/training-plan")
def training_plan(user_id: Annotated[int, Depends(signed_in_user)], response: Response) -> TrainingPlan:
    response.headers["Cache-Control"] = "no-store"
    return read_plan(user_id)


class PlanCopyUpdate(BaseModel):
    expected_revision: int = Field(ge=0, lt=2_147_483_647)
    plan: TrainingPlan


class SavedPlanCopy(BaseModel):
    revision: int
    plan: TrainingPlan


def validated_copy(assigned: TrainingPlan, edited: TrainingPlan) -> TrainingPlan:
    title = edited.name.strip()
    if not 1 <= len(title) <= 120 or len(assigned.days) != len(edited.days):
        raise HTTPException(422, "Die Plankopie passt nicht zum zugewiesenen Plan.")
    days = []
    for assigned_day, edited_day in zip(assigned.days, edited.days):
        if assigned_day.name != edited_day.name or len(assigned_day.exercises) != len(edited_day.exercises):
            raise HTTPException(422, "Die Plankopie passt nicht zum zugewiesenen Plan.")
        exercises = []
        for original, change in zip(assigned_day.exercises, edited_day.exercises):
            reps = change.reps.strip()
            if original.name != change.name or not 1 <= change.sets <= 999 or not 1 <= len(reps) <= 80:
                raise HTTPException(422, "Übung, Sätze oder Wiederholungen sind ungültig.")
            exercises.append(original.model_copy(update={"sets": change.sets, "reps": reps}))
        days.append(assigned_day.model_copy(update={"exercises": exercises}))
    return TrainingPlan(name=title, days=days)


@app.get("/api/v1/training-plan/copy")
def get_plan_copy(user_id: Annotated[int, Depends(signed_in_user)], response: Response) -> SavedPlanCopy:
    with database() as connection:
        row = connection.execute(
            text("SELECT plan_json, revision FROM training_plan_copies WHERE user_id = :user_id"),
            {"user_id": user_id},
        ).mappings().one_or_none()
    if row is None:
        raise HTTPException(404, "Für dieses Konto gibt es noch keine gespeicherte Plankopie.")
    response.headers["Cache-Control"] = "no-store"
    return SavedPlanCopy(revision=row["revision"], plan=TrainingPlan.model_validate_json(row["plan_json"]))


@app.put("/api/v1/training-plan/copy")
def save_plan_copy(request: PlanCopyUpdate, user_id: Annotated[int, Depends(signed_in_user)],
                   response: Response) -> SavedPlanCopy:
    plan = validated_copy(read_plan(user_id), request.plan)
    parameters = {"user_id": user_id, "plan": plan.model_dump_json(), "revision": request.expected_revision}
    with database() as connection:
        if request.expected_revision == 0:
            saved = connection.execute(
                text("""
                INSERT INTO training_plan_copies (user_id, plan_json, revision)
                VALUES (:user_id, :plan, 1)
                ON CONFLICT(user_id) DO NOTHING
                """),
                parameters,
            )
        else:
            saved = connection.execute(
                text("""
                UPDATE training_plan_copies SET plan_json = :plan, revision = revision + 1
                WHERE user_id = :user_id AND revision = :revision
                """),
                parameters,
            )
        if saved.rowcount != 1:
            raise HTTPException(409, "Die Plankopie wurde inzwischen geändert. Lade sie erneut.")
    response.headers["Cache-Control"] = "no-store"
    return SavedPlanCopy(revision=request.expected_revision + 1, plan=plan)


class CustomerCreate(LoginRequest):
    plan: TrainingPlan


class AdminCustomer(BaseModel):
    id: int
    email: str


def require_admin(user_id: Annotated[int, Depends(signed_in_user)]) -> int:
    owner_email = os.environ.get("PF_COACH_OWNER_EMAIL", "").strip().lower()
    if not owner_email or owner_email == DEMO_EMAIL:
        raise HTTPException(403, "Kein Zugriff auf den Adminbereich.")
    with database() as connection:
        email = connection.execute(
            text("SELECT email FROM users WHERE id = :id"), {"id": user_id},
        ).scalar_one_or_none()
    if email != owner_email:
        raise HTTPException(403, "Kein Zugriff auf den Adminbereich.")
    return user_id


AdminUser = Annotated[int, Depends(require_admin)]


def validate_assigned_plan(plan: TrainingPlan) -> None:
    if not plan.name.strip() or not plan.days:
        raise HTTPException(422, "Gib einen Plannamen und mindestens einen Trainingstag an.")
    for day in plan.days:
        if not day.name.strip() or not day.exercises:
            raise HTTPException(422, "Jeder Trainingstag braucht einen Namen und mindestens eine Übung.")
        for exercise in day.exercises:
            if not exercise.name.strip() or exercise.sets < 1 or not exercise.reps.strip():
                raise HTTPException(422, "Jede Übung braucht einen Namen, Sätze und Wiederholungen oder Haltezeit.")


@app.get("/admin", include_in_schema=False)
def admin_page() -> FileResponse:
    return FileResponse(
        BACKEND_DIR / "admin" / "index.html",
        headers={
            "Cache-Control": "no-store",
            "Content-Security-Policy": (
                "default-src 'self'; base-uri 'none'; frame-ancestors 'none'; "
                "object-src 'none'; form-action 'self'"
            ),
            "Referrer-Policy": "no-referrer",
        },
    )


app.mount("/admin/assets", StaticFiles(directory=BACKEND_DIR / "admin"), name="admin-assets")


@app.get("/api/v1/admin/customers", response_model=list[AdminCustomer])
def list_customers(_admin: AdminUser, response: Response) -> list[AdminCustomer]:
    with database() as connection:
        rows = connection.execute(
            text("SELECT id, email FROM users WHERE email <> :demo ORDER BY email"),
            {"demo": DEMO_EMAIL},
        ).mappings().all()
    response.headers["Cache-Control"] = "no-store"
    return [AdminCustomer.model_validate(row) for row in rows]


@app.post("/api/v1/admin/customers", status_code=201)
def create_customer(request: CustomerCreate, _admin: AdminUser, response: Response) -> AdminCustomer:
    email = request.email.strip().lower()
    if email.count("@") != 1 or not all(email.split("@")) or any(c.isspace() for c in email):
        raise HTTPException(422, "Bitte gib eine E-Mail-Adresse ein.")
    if not request.password.strip():
        raise HTTPException(422, "Bitte gib ein Passwort ein.")
    validate_assigned_plan(request.plan)
    with database() as connection:
        if not insert_account(connection, email, request.password):
            raise HTTPException(409, "Diese E-Mail-Adresse ist bereits vergeben.")
        assign_initial_plan(connection, email, request.plan)
        customer_id = connection.execute(
            text("SELECT id FROM users WHERE email = :email"), {"email": email},
        ).scalar_one()
    response.headers["Cache-Control"] = "no-store"
    return AdminCustomer(id=customer_id, email=email)


@app.get("/api/v1/admin/customers/{customer_id}/training-plan")
def get_customer_plan(customer_id: int, _admin: AdminUser, response: Response) -> TrainingPlan:
    with database() as connection:
        row = connection.execute(
            text("""
            SELECT p.plan_json FROM training_plans AS p
            JOIN users AS u ON u.id = p.user_id
            WHERE u.id = :id AND u.email <> :demo
            """),
            {"id": customer_id, "demo": DEMO_EMAIL},
        ).scalar_one_or_none()
    if row is None:
        raise HTTPException(404, "Für dieses Konto wurde kein Plan gefunden.")
    response.headers["Cache-Control"] = "no-store"
    return TrainingPlan.model_validate_json(row)


@app.put("/api/v1/admin/customers/{customer_id}/training-plan")
def update_customer_plan(customer_id: int, plan: TrainingPlan, _admin: AdminUser,
                         response: Response) -> TrainingPlan:
    validate_assigned_plan(plan)
    with database() as connection:
        result = connection.execute(
            text("""
            UPDATE training_plans SET plan_json = :plan
            WHERE user_id = :id AND EXISTS (
                SELECT 1 FROM users WHERE id = :id AND email <> :demo
            )
            """),
            {"plan": plan.model_dump_json(), "id": customer_id, "demo": DEMO_EMAIL},
        )
        if result.rowcount != 1:
            raise HTTPException(404, "Für dieses Konto wurde kein Plan gefunden.")
    response.headers["Cache-Control"] = "no-store"
    return plan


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
