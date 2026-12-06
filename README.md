# Python Fitness Coaching

Lokale Android-Demo für persönliches Coaching. Ein Testkonto zeigt einen zugewiesenen Trainingsplan mit einem vorhandenen Clip von Ivans Schultertraining. Die Daten für Sätze und Wiederholungen sind Beispiele.

## Backend starten

Öffne PowerShell im Ordner `backend`. Beim ersten Start:

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

Starte dann die API:

```powershell
.\.venv\Scripts\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8002
```

Die API-Dokumentation öffnet sich unter [localhost:8002/docs](http://127.0.0.1:8002/docs). Beim Start legt die API die SQLite-Datei `coaching.sqlite3` an und befüllt sie mit dem Testkonto und dessen Plan.

## Android-App starten

1. Öffne den Ordner `android` in Android Studio und starte einen Emulator. Du kannst auch ein Android-Handy mit aktiviertem USB-Debugging verbinden.
2. Führe `adb reverse tcp:8002 tcp:8002` in PowerShell aus. Bei mehreren Geräten lässt sich das Ziel mit `adb -s <Geräte-ID> reverse tcp:8002 tcp:8002` auswählen.
3. Starte die Debug-Version über **Run** und tippe auf **Mit Demokonto testen**. Der Button verwendet `demo@pythonfitness.test` und `TrainingDemo2026!`.

## So kommt der Plan in die App

1. `POST /api/v1/auth/login` prüft die Anmeldedaten und gibt ein zeitlich begrenztes Token zurück.
2. `GET /api/v1/training-plan` verwendet das Token, um aus SQLite den zugewiesenen Plan zu laden.
3. Die App sendet das Token auch beim Abruf des Videos. Die API prüft, ob der Videopfad im Plan des angemeldeten Kontos steht.

`backend/main.py` enthält die API und das Demo-Schema. `CoachingApi.java` verarbeitet HTTP-Anfragen und JSON. `MainActivity.java` verbindet die Anfragen mit Anmeldung, Planansicht und Videoplayer.
