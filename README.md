# WarrantyGuard AI – Intelligent Warranty & Claims Fraud Investigation Agent

Java 21 · Spring Boot 3.4 · Spring Security (JWT) · Spring Data JPA · MySQL 8 + Flyway · Spring AI · PDFBox · Tesseract OCR · React 18 · Vite · Bootstrap · Recharts · Formik/Yup

<<<<<<< HEAD
The AI **assists** investigators. It scores claims, explains every red flag with evidence and suggests next steps.
It never approves/rejects a claim and never labels a customer a fraudster – only a human Manager can do that.

## 1. What is inside
| Folder | Content |
|---|---|
| `backend/` | Spring Boot REST API, rule engine, document intelligence, AI agent, reports, Flyway migration, tests |
| `frontend/` | React single-page app (dashboard, claims, cases, AI assistant, admin) + tests |
| `docker-compose.yml` | MySQL + backend (with Tesseract installed) + nginx-served frontend |
| `docs/` | Documentation PDF (explanations, resume summary, interview Q&A) |

## 2. Prerequisites
* JDK 21, Maven 3.9+ (backend) · Node 20+ and npm (frontend)
* MySQL 8 **or** nothing (use the in-memory H2 profile for a 2-minute try-out)
* Optional: Tesseract OCR (real OCR for scanned PDFs/photos). Without it the app still works: PDFs with a text layer are read by PDFBox, and scanned files are marked `OCR: UNAVAILABLE` (never faked).
  * Windows: install from the UB-Mannheim build, then set `TESSDATA_PREFIX` to its `tessdata` folder
  * macOS: `brew install tesseract` (`TESSDATA_PREFIX=/opt/homebrew/share/tessdata`)
  * Ubuntu: `sudo apt install tesseract-ocr tesseract-ocr-eng libtesseract-dev`

## 3. Run it – fastest path (H2, no database install)
```bash
# terminal 1 – backend on :8080
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=h2

# terminal 2 – frontend on :5173
cd frontend
npm install
npm run dev
```
Open http://localhost:5173 and log in with a demo account (below).

## 4. Run it with MySQL (normal mode)
1. Start MySQL 8 and make sure the user can create the `warrantyguard` database (the JDBC URL has `createDatabaseIfNotExist=true`).
2. Set environment variables (defaults in brackets):
   `DB_URL` `DB_USER` (root) `DB_PASSWORD` (root) `JWT_SECRET` (dev default – **change it**, 32+ chars)
3. `cd backend && mvn spring-boot:run` – Flyway creates all 17 tables from `V1__init_schema.sql` automatically.
4. `cd frontend && npm install && npm run dev`

## 5. Run everything with Docker
```bash
cp .env.example .env        # edit JWT_SECRET and DB_PASSWORD
docker compose up --build   # open http://localhost:8081
```

## 6. Demo accounts (created on first start; password = `SEED_PASSWORD`, default `ChangeMe@123`)
| Role | E-mail |
|---|---|
| Admin | admin@warrantyguard.local |
| Investigator | investigator@warrantyguard.local (and investigator2@…) |
| Claims Officer | officer@warrantyguard.local |
| Manager | manager@warrantyguard.local |
| Customer | customer@warrantyguard.local |
=======
>>>>>>> 0446e37228e44bb30cb24692a2f097ed08c93dc1

Demo customers, products, warranties and 7 claims are seeded so every screen has data. They deliberately trigger rules
(expired warranty, repeated serial, frequent claimant, shared address, damage-before-purchase).
Turn off with `SEED_DEMO_DATA=false` (keep accounts) or `SEED_ENABLED=false` (nothing) – **always do this in production.**

## 7. A 5-minute walkthrough
1. Log in as **officer** → *New Claim* for a customer with serial `LT-ASH-2002` → the claim is created and analysed instantly (warranty expired).
2. Upload an invoice PDF on the claim page → the score refreshes; edit/verify extracted fields.
3. Log in as **investigator** → Dashboard → open a high-risk claim → *Open investigation case* → add notes/evidence → *Submit for approval*.
4. Ask the **AI Assistant** "Why was this claim classified as high risk?" – the answer lists indicators with `[indicator:id]` evidence tags.
5. Log in as **manager** → case → *Record decision*. Download the **PDF report**. Admin → audit log.

## 8. Enabling the LLM (optional)
By default (`AI_ENABLED=false`) the assistant answers straight from database evidence – no data leaves your machine.
To let an LLM phrase answers: `AI_ENABLED=true`, `OPENAI_API_KEY=...` (and optionally `OPENAI_BASE_URL`, `OPENAI_MODEL`). Any OpenAI-compatible endpoint
(including a local one) works. Only claim facts without customer names/contact details are sent. Keys are read from environment variables, never hard-coded.

## 9. Tests, API docs, health
* Backend: `cd backend && mvn test` (unit + Spring Boot integration test on H2)
* Frontend: `cd frontend && npm test`
* Swagger UI: http://localhost:8080/swagger-ui.html · Health: http://localhost:8080/actuator/health

## 10. Configuration reference (environment variables)
`DB_URL DB_USER DB_PASSWORD JWT_SECRET JWT_EXPIRATION_MINUTES CORS_ORIGINS STORAGE_DIR OCR_ENABLED TESSDATA_PREFIX AI_ENABLED OPENAI_API_KEY OPENAI_BASE_URL OPENAI_MODEL MAIL_ENABLED MAIL_FROM DEV_RETURN_RESET_TOKEN SEED_ENABLED SEED_DEMO_DATA SEED_PASSWORD`
Fraud thresholds and rule weights live under `app.fraud.*` in `application.yml` (e.g. `app.fraud.weights.WARRANTY_EXPIRED: 40`).
For e-mail notifications also set `spring.mail.host/port/username/password` and `MAIL_ENABLED=true`.

## 11. Production checklist
Set a strong `JWT_SECRET`; `DEV_RETURN_RESET_TOKEN=false`; `SEED_ENABLED=false`; HTTPS in front (reverse proxy); restrict `CORS_ORIGINS`;
back up MySQL (`mysqldump`) and the `uploads/` volume; move uploaded files to object storage for multi-instance deployments.

## 11b. Troubleshooting
* **`cannot find symbol: getId()/setRole()/log/getJwt()` during `mvn compile`** – Lombok was not run. The pom now configures it explicitly (needed on JDK 23+).
  Run `mvn clean test`. JDK 21 (LTS) is the recommended version: check with `java -version` and `mvn -v`.

## 12. Honest status notes
* The React app was built (`npm run build`) and its tests executed successfully during development.
* The Java backend was written and syntax-checked, but **could not be compiled or run in the authoring sandbox** (no Maven Central access). Run `mvn test` first; if
  your IDE reports a small compile issue, it will be a one-line fix – please report it back.
* WebSocket notifications authenticate with `?token=` (browsers cannot set headers on WebSockets); polling every 60 s is the fallback.
