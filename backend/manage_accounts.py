"""Create a coaching account with a separate assigned plan."""
import argparse
from getpass import getpass
from pathlib import Path

from pydantic import ValidationError

from main import LoginRequest, OWNER_PLAN, TrainingPlan, assign_initial_plan, insert_account
from storage import database, engine, initialize_schema


def main() -> None:
    parser = argparse.ArgumentParser(description="Coaching-Konto anlegen.")
    parser.add_argument("email")
    parser.add_argument("--plan", type=Path, help="Datei mit eigenem Trainingsplan im API-JSON-Format.")
    args = parser.parse_args()
    email = args.email.strip().lower()
    if email.count("@") != 1 or any(part == "" for part in email.split("@")) or any(c.isspace() for c in email):
        parser.error("Bitte eine E-Mail-Adresse eingeben.")

    if args.plan is None:
        plan = OWNER_PLAN
    else:
        try:
            plan = TrainingPlan.model_validate_json(args.plan.read_text(encoding="utf-8"))
        except (OSError, ValidationError, UnicodeError):
            parser.error("Die Datei enthält keinen lesbaren Trainingsplan.")

    print(f"Datenbank: {engine.dialect.name}")
    password = getpass("Passwort für das neue Konto: ")
    if not password.strip() or password != getpass("Passwort bestätigen: "):
        parser.error("Bitte zweimal dasselbe nichtleere Passwort eingeben.")
    try:
        credentials = LoginRequest(email=email, password=password)
    except ValidationError:
        parser.error("E-Mail oder Passwort ist zu lang.")

    initialize_schema()
    with database() as connection:
        if not insert_account(connection, credentials.email, credentials.password):
            parser.error("Ein Konto mit dieser E-Mail existiert bereits.")
        assign_initial_plan(connection, credentials.email, plan)
    print("Konto mit eigenem Trainingsplan angelegt.")


if __name__ == "__main__":
    main()
