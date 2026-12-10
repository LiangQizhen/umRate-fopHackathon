# UM-Rate

UM-Rate is a review website for Universiti Malaya students. Students rate and review campus **courses**, **cafes**, **study spots** and **student parties**, read an AI-written summary of what other students said, and suggest new listings. Admins moderate flagged reviews and suggestions.

The backend is plain Java (JDK 17 or newer, no external libraries). The frontend is a single page in `web/`, served by the Java server.

## Features

| Area | What it does |
|---|---|
| Sign up and login | Matric number (exactly 8 digits) and UM Siswamail (`@siswa.um.edu.my`). Passwords are stored as SHA-256 hashes. |
| Ratings | Every category has 4 criteria scored 1 to 5, plus a comment of 10 to 500 characters. One review per student per item. |
| Student parties | One review per party **per semester**, and the reviewer is always shown as Anonymous. |
| Helpful votes | One vote per student per review. Pressing Helpful again removes the vote. |
| Reports | A student can report someone else's review once. |
| Photos | Optional photo on a review, up to 2 MB, sent as Base64. Parties never take a photo. |
| AI moderation | Each new or edited comment is checked: **OK**, **FLAG** (saved as flagged for an admin) or **BLOCK** (rejected). |
| AI summary | Items with 3 or more visible reviews get a pros / cons / verdict summary. |
| Suggestions | Students suggest new listings. At most 3 waiting suggestions each. Admins add or reject them. |
| Admin desk | Review flagged comments, manage items, handle suggestions. |

## Run

From the project folder (so `data/` and `web/` are found):

```
javac -d out src/umrate/*.java src/umrate/*/*.java
java -cp out umrate.Main
```

Then open http://localhost:8080.

## Text-menu mode (console)

Besides the web GUI, UM-Rate also runs as a Java text menu using `Scanner` (hackathon requirement). It uses the **same** managers, exceptions and `data/` text files as the web server — no business rules are duplicated. Run it from the project folder:

```
java -cp out umrate.ConsoleMain
```

The menu adapts to your role: guests can browse, search, view items and login/register; students can rate, edit and delete their reviews, vote Helpful, report reviews and suggest listings; admins can add, rename and delete listings, work the moderation desk and handle suggestions. Enter `0` to go back or exit, and invalid input is re-asked instead of crashing.

**Important:** the console and the web server must not run at the same time against the same `data/` files. Both load the files at start-up and rewrite them after every change, so a simultaneous run would let the last save overwrite the other's data. Run one at a time, unless file access is later made safe for concurrent writes.

## Demo accounts

| Role | Matric no. | Password |
|---|---|---|
| Student | `22102345` | `demo1234` |
| Admin | `00000001` | `admin1234` |

These are in `data/users.txt`. Accounts created on the sign-up page are written to the same file.

## AI setup (ILMU)

The AI features use the [ILMU API](https://docs.ilmu.ai) from YTL AI Labs (standard Chat Completions format, hosted in Malaysia). The default model is `ilmu-mini-v3.3`.

All outbound AI requests go through one helper class, `umrate.ai.AIHelper`, with the required contract:

```
String ask(String prompt)
```

It uses `java.net.HttpURLConnection` with a 10-second connect timeout and a 20-second read timeout, and builds and parses the JSON with plain `String` methods (`indexOf` / `substring`) — no external JSON library. When the key is missing, the request fails, the response is unsuccessful, or the reply cannot be parsed, `ask` throws the custom `AIServiceException`.

1. Create an API key in the ILMU console (it starts with `sk-`).
2. Give the key to the program in one of three ways:
    - **`config.txt` (recommended, hackathon requirement):** copy `config.example.txt` to a root-level `config.txt` (next to `README.md`, *not* inside `data/`) and paste your key after `ILMU_API_KEY=`.
    - environment variable: `set ILMU_API_KEY=sk-...` (Windows cmd) or `$env:ILMU_API_KEY="sk-..."` (PowerShell)
    - a file named `apikey.txt` in the project folder containing only the key
3. Start the server or the console. The start-up line says `AI online` when a key was found.
4. Optional: set `ILMU_MODEL` to use another model, for example `ilmu-v3.1`.

Note: `data/config.txt` is a different file (application settings such as `currentSemester`) and stays tracked in Git. The root-level `config.txt` only holds the AI key and is never committed (`/config.txt` is in `.gitignore`; the safe placeholder lives in the tracked `config.example.txt`).

**No key, or the AI is down?** The demo does not freeze. `AIHelper.ask` throws `AIServiceException`; both AI features catch it — comment moderation falls back to a word list (insults are blocked, serious claims such as "scam" are flagged) and the review summary shows "AI summary unavailable" — and the rest of the program keeps running. The key is never printed or logged.

### AI log (`ai_log.txt`)

Every AI reply **shown to a user** is appended to `ai_log.txt` in the project root (one line per reply, `|`-separated):

```
2026-12-10 14:03:21 | SUMMARY | F003 KK12 Cafe | PROS: ... | CONS: ... | VERDICT: ...
2026-12-10 14:05:47 | MODERATION | FLAG <comment text> | Serious claim
```

The first field is a timestamp, then the feature (`SUMMARY` or `MODERATION`), a short context label (the item and its name, or the moderated comment), then the reply. The log records only what was displayed — never the API key or the raw prompt. Failures to write the log are ignored so the application keeps running. `ai_log.txt` is in `.gitignore`.

## Sign-up email code (OTP)

Sign-up has two steps: the student presses **Send code to my Siswamail**, then types the 6-digit code from that email. The Siswamail must be the student's own: `<matric no.>@siswa.um.edu.my`. A code is valid for 10 minutes, allows 5 tries, and a new one can be asked for once a minute.

To send real emails, give the server a sender account (a Gmail account works):

1. On that Google account, turn on 2-Step Verification, then create an **App password**.
2. Either set `UMRATE_SMTP_USER` and `UMRATE_SMTP_PASS`, or create `smtp.txt` in the project folder with two lines: the sender email, then the app password.
3. Start the server and sign up. The server console says `emailed to ...`.

**No sender account?** The code is printed in the server console instead (`[sign-up code, demo mode] ... -> 123456`), so sign-up still works for the demo. Never commit `smtp.txt` (it is in `.gitignore`).

## Project layout

| Folder | Contents |
|---|---|
| `src/umrate/model` | `RateableItem` with subclasses `Course`, `Cafe`, `StudySpot`, `StudentParty`; `User` with subclasses `Student`, `Admin`; `Review`, `Suggestion`, `Session` |
| `src/umrate/manager` | `UserManager`, `ItemManager`, `ReviewManager`, `SuggestionManager`: all business rules |
| `src/umrate/storage` | `FileHandler`: reads and writes every text file in `data/` |
| `src/umrate/exception` | `UMRateException` and its subclasses (one per rule a user can break) |
| `src/umrate/ai` | `AIService`: moderation, summary, offline fallback |
| `src/umrate/mail` | `Mailer`: emails the 6-digit sign-up code (or prints it in demo mode) |
| `src/umrate/api` | `ApiServer` (HTTP routes under `/api/`), `JsonUtil` |
| `data/` | Text-file storage. `photos/` holds review photos |
| `web/` | The frontend, served at `/` |

## Design notes

- **Inheritance and polymorphism.** `RateableItem` and `User` are parents with subclasses. Subclasses override (`@Override`) `getCriteria`, `calculateOverallScore`, `checkCanRate`, `getReviewerDisplayName`, `getFilters`, `matchesFilter` and `toFileLine`, so a party can change the "one review" rule and hide the reviewer name, and each category has its own quick filters, without special cases elsewhere.
- **All processing in Java.** The web page only shows what the API returns: scores, star distribution, score by semester, quick filters, ranking, search results and every rule check (each error shows the Java exception that was thrown).
- **No `java.util` collections.** Everything is stored in plain arrays with counters (`java.util.Base64` is used for photos only, and it is not a collection).
- **Custom exceptions.** Errors the user can cause are thrown as exceptions and turned into JSON in one place in `ApiServer`. Nothing returns `null` or `false` to mean an error.
- **Text-file storage.** One `|`-separated line per record, loaded at start-up and saved after every change.

## Data files

| File | Holds |
|---|---|
| `users.txt` | `ROLE`, matric no., name, password hash, Siswamail (5th field, for accounts made on the sign-up page) |
| `items.txt` | Courses, cafes, study spots and parties |
| `details.txt` | Photo, facts and tags of each item: `F001\|PHOTO\|f4`, `F001\|FACT\|Price\|RM5 to RM10`, `F001\|TAG\|cheap` |
| `reviews.txt` | Reviews with scores, status, date, optional photo and comment |
| `votes.txt` | Helpful votes (review id, matric no.) |
| `reports.txt` | Reports (review id, matric no., reason) |
| `suggestions.txt` | Suggested listings and their supporters |
| `config.txt` | `currentSemester=...` (in `data/`; the root-level `config.txt` is the untracked AI-key file) |

## SDG connection: SDG 4 — Quality Education

UM-Rate supports **UN Sustainable Development Goal 4 (Quality Education)**, in particular target 4.1 (ensure all learners receive relevant and effective learning outcomes) and target 4.a (build and improve education facilities that are child-friendly and effective learning environments):

- **Course ratings** help students choose subjects that match their needs. The four criteria (difficulty, workload, usefulness, teaching materials), the score-by-semester trend and the AI pros/cons/verdict summary make the real learning experience of a course visible in one place, so students can make informed study choices instead of relying on hearsay.
- **Learning-location information** for cafes, study spots and libraries (location, price, opening hours, tags such as `aircon`, `sockets`, `late`) plus student scores for quietness, seats, sockets and WiFi help students find effective study environments on campus.
- **The suggestion system** lets students flag missing or under-listed learning resources and vote for them, so popular demand for better learning facilities becomes visible to administrators.

## Matric numbers

A matric number is exactly **8 digits**, the same on sign-up and login. The admin demo account uses `00000001` so it passes the same check.
